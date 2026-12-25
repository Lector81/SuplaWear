package pl.lector.suplawear

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class Release(val version: String, val notes: String)

/** Porownanie numerow wersji: 0.10.0 jest nowsza niz 0.9.1 */
fun newer(a: String, b: String): Boolean {
    val x = a.split('.').map { it.toIntOrNull() ?: 0 }
    val y = b.split('.').map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(x.size, y.size)) { val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }; if (d != 0) return d > 0 }
    return false
}
fun versionFromTag(url: String): String? = Regex("/releases/tag/v(\\d+(?:\\.\\d+)+)$").find(url)?.groupValues?.get(1)

/** Z pliku ZMIANY.md: opis wszystkich wersji nowszych od zainstalowanej, bez znacznikow Markdown */
fun notesSince(md: String, installed: String): String = md.split(Regex("(?m)^## ")).drop(1).filter { newer(it.lineSequence().first().trim(), installed) }
    .joinToString("\n") { it.substringAfter('\n', "").trim() }
    .replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1").replace("**", "").replace("`", "").replace(Regex("(?m)^- "), "• ").replace(Regex("\n{2,}"), "\n").trim()

/** Nowe wersje z GitHuba. Nic nie pobiera ani nie instaluje bez dotkniecia "Aktualizuj", a instalacje potwierdza jeszcze system. */
object Updater {
    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object Latest : State
        data class Available(val r: Release) : State
        data class NeedPermission(val r: Release) : State
        data class Downloading(val r: Release, val percent: Int) : State
        data class Confirm(val r: Release) : State
        data class Failed(val text: String, val r: Release?) : State
    }
    val state = MutableStateFlow<State>(State.Idle)

    private const val REPO = "https://github.com/Lector81/SuplikWearOS"
    private const val RAW = "https://raw.githubusercontent.com/Lector81/SuplikWearOS"
    private const val DAY = 24 * 3600 * 1000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var quiet = false           // trwa sprawdzanie w tle; dotkniecie przycisku ma pierwszenstwo
    private fun busy() = job?.isActive == true && !quiet

    /** Po otwarciu aplikacji: przypomina znaleziona wersje, a raz na dobe sprawdza (jesli wlaczone) */
    fun onStart(ctx: Context, store: Store) {
        val s = state.value
        if (s is State.NeedPermission && ctx.packageManager.canRequestPackageInstalls()) { update(ctx, s.r); return }
        if (s == State.Idle && newer(store.newVersion, BuildConfig.VERSION_NAME)) state.value = State.Available(Release(store.newVersion, store.newNotes))
        val age = System.currentTimeMillis() - store.lastCheck
        if ((s == State.Idle || s is State.Available) && store.autoUpdate && (age < 0 || age > DAY)) check(store, manual = false)
    }

    @Synchronized fun check(store: Store, manual: Boolean) {
        if (if (manual) busy() else job?.isActive == true) return
        job?.cancel()
        quiet = !manual
        if (manual) state.value = State.Checking
        job = scope.launch {
            if (!manual) delay(3000)                                    // najpierw polaczenie z SUPLA
            try {
                val r = latest()
                ensureActive()
                store.lastCheck = System.currentTimeMillis()
                store.newVersion = r?.version ?: ""
                store.newNotes = r?.notes ?: ""
                state.value = if (r != null) State.Available(r) else if (manual) State.Latest else State.Idle
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                Log.w("suplawear", "Aktualizacje: $e")
                if (manual) state.value = State.Failed("Nie udało się sprawdzić. Zegarek nie ma internetu albo GitHub nie odpowiada.", null)
            }
        }
    }

    private fun open(url: String, follow: Boolean) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000; readTimeout = 20000; instanceFollowRedirects = follow
    }

    /** Adres "najnowsze wydanie" przekierowuje do strony z numerem wersji */
    private fun latest(): Release? {
        var url = "$REPO/releases/latest"
        var version: String? = null
        for (i in 0 until 5) {
            val c = open(url, false)
            val to = try { if (c.responseCode in 300..399) c.getHeaderField("Location") else null } finally { c.disconnect() } ?: break
            url = URL(URL(url), to).toString()
            if (!url.startsWith("https://github.com/")) break
            version = versionFromTag(url)
            if (version != null) break
        }
        val v = version ?: throw IOException("brak numeru wersji")
        if (!newer(v, BuildConfig.VERSION_NAME)) return null
        val notes = runCatching {
            val c = open("$RAW/v$v/ZMIANY.md", true)
            try { notesSince(c.inputStream.bufferedReader().readText(), BuildConfig.VERSION_NAME).take(1200) } finally { c.disconnect() }
        }.getOrDefault("")
        return Release(v, notes)
    }

    /** "Aktualizuj": zgoda na instalowanie, pobranie, sprawdzenie pliku i pytanie systemu */
    @Synchronized fun update(ctx: Context, r: Release) {
        if (busy()) return
        job?.cancel()
        quiet = false
        val app = ctx.applicationContext
        if (!app.packageManager.canRequestPackageInstalls() && state.value !is State.NeedPermission) { state.value = State.NeedPermission(r); return }
        state.value = State.Downloading(r, 0)
        job = scope.launch {
            val f = File(app.cacheDir, "nowa.apk")
            try {
                // Plik pod dawna nazwa jest w kazdym wydaniu: szukaja go tez wersje sprzed zmiany nazwy na Suplik
                download("$REPO/releases/download/v${r.version}/SuplaWear.apk", f) { state.value = State.Downloading(r, it) }
                val info = app.packageManager.getPackageArchiveInfo(f.path, 0)
                if (info?.packageName != app.packageName || info.longVersionCode <= BuildConfig.VERSION_CODE) throw IOException("zły plik")
                state.value = State.Confirm(r)
                install(app, f)
            } catch (e: Exception) {
                Log.w("suplawear", "Aktualizacja: $e")
                state.value = State.Failed("Nie udało się pobrać nowej wersji. Sprawdź internet i miejsce na zegarku.", r)
            } finally { f.delete() }
        }
    }

    /** Ekran systemu "instalowanie nieznanych aplikacji"; gdy zegarek go nie ma, probujemy od razu */
    fun askPermission(ctx: Context, r: Release) {
        try { ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))) }
        catch (e: Exception) { Log.w("suplawear", "Brak ekranu zgody: $e"); update(ctx, r) }
    }

    private fun download(url: String, f: File, progress: (Int) -> Unit) {
        val c = open(url, true)
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val size = c.contentLengthLong
            var got = 0L
            var shown = 0
            c.inputStream.use { i -> f.outputStream().use { o ->
                val buf = ByteArray(32768)
                while (true) {
                    val n = i.read(buf); if (n < 0) break
                    o.write(buf, 0, n); got += n
                    if (size > 0) { val p = (got * 100 / size).toInt(); if (p != shown) { shown = p; progress(p) } }
                }
            } }
            if (size > 0 && got != size) throw IOException("niepełny plik")
        } finally { c.disconnect() }
    }

    private fun install(app: Context, f: File) {
        val pi = app.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(app.packageName); setSize(f.length()) }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("SuplaWear.apk", 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o) }; s.fsync(o) }
            // System dopisuje wynik do intencji, stad MUTABLE; odbiorca jest wskazany wprost i nieudostepniony innym
            val back = PendingIntent.getBroadcast(app, id, Intent(app, InstallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            s.commit(back.intentSender)
        }
    }

    fun onResult(ctx: Context, i: Intent) {
        val r = (state.value as? State.Confirm)?.r
        val msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        when (val st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> try {
                @Suppress("DEPRECATION") val ask = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
                ctx.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) { Log.w("suplawear", "Instalacja: $e"); state.value = State.Failed(BLOCKED, r) }
            PackageInstaller.STATUS_SUCCESS -> state.value = State.Idle
            PackageInstaller.STATUS_FAILURE_ABORTED -> state.value = if (r != null) State.Available(r) else State.Idle
            else -> {
                Log.w("suplawear", "Instalacja: $st $msg")
                state.value = State.Failed(when (st) {
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "Na zegarku brakuje miejsca."
                    PackageInstaller.STATUS_FAILURE_CONFLICT -> "Masz wersję z innym podpisem. Usuń ją i zainstaluj nową z komputera."
                    else -> BLOCKED
                }, r)
            }
        }
    }
    private const val BLOCKED = "Zegarek nie pozwolił na instalację. Zaktualizuj aplikację instalatorem na komputerze."
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) = Updater.onResult(ctx, i)
}
