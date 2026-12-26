package pl.lector.suplawear

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket

enum class Link { NO_CONFIG, CONNECTING, OK, ERROR }
data class Status(val link: Link, val text: String = "")

/** Polaczenie z SUPLA: gdy aplikacja jest na ekranie, a na chwile takze po spojrzeniu na kafelek z odczytami. */
class Supla(private val store: Store) {
    val status = MutableStateFlow(Status(Link.CONNECTING))
    val data = MutableStateFlow(parseSnapshot(store.cache))
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private var worker: Worker? = null
    private var forTile = false          // polaczenie otwarte tylko dla kafelka
    var demo = false

    @Synchronized fun start() {
        forTile = false
        if (demo || worker != null) return
        worker = Worker().also { it.start() }
    }
    @Synchronized fun stop() {
        if (worker != null && !demo && status.value.link == Link.OK) store.cacheTime = System.currentTimeMillis()      // do tej chwili lista byla na biezaco
        worker?.finish()
        worker = null
    }
    @Synchronized fun restart() { stop(); start() }

    /** Kafelek: polacz sie, pobierz aktualne wartosci i rozlacz. Czeka na wynik; false = nic nowego. */
    fun refresh(timeoutMs: Long): Boolean {
        val w = synchronized(this) {
            if (demo || worker != null || store.email.isEmpty()) return false
            forTile = true
            Worker().also { worker = it; it.start() }
        }
        val ok = w.loaded.await(timeoutMs, TimeUnit.MILLISECONDS)
        synchronized(this) { if (worker === w && forTile) { w.finish(); worker = null } }       // aplikacja mogla w tym czasie przejac polaczenie
        return ok
    }

    fun send(id: Int, op: Int, param: Int = 0) {
        val w = synchronized(this) { worker }
        if (demo || w == null || status.value.link != Link.OK) { messages.tryEmit(if (demo) "Tryb przykładowy" else "Brak połączenia z SUPLA"); return }
        w.queue.put(Event.Command(id, op, param))
    }

    private sealed interface Event {
        class Data(val gen: Int, val bytes: ByteArray?) : Event         // null = polaczenie zamkniete
        class Command(val id: Int, val op: Int, val param: Int) : Event
        data object Stop : Event
    }

    private inner class Worker : Thread("supla") {
        val queue = LinkedBlockingQueue<Event>()
        val loaded = CountDownLatch(1)
        @Volatile private var running = true
        @Volatile private var socket: SSLSocket? = null
        private var gen = 0
        private var versionTries = 0

        fun finish() {
            running = false
            queue.put(Event.Stop)
            val s = socket
            if (s != null) Thread { runCatching { s.close() } }.start()
        }

        private fun set(link: Link, text: String = "") { if (running) status.value = Status(link, text) }

        override fun run() = synchronized(core) {                       // poprzednie polaczenie musi sie najpierw skonczyc
            var wait = 2000L
            while (running) {
                if (store.email.isEmpty()) { set(Link.NO_CONFIG); break }
                set(Link.CONNECTING)
                val t0 = SystemClock.elapsedRealtime()
                val (text, pause) = try { session() } catch (e: Exception) { Log.w("suplawear", "Polaczenie: $e"); describe(e) to 0L }
                runCatching { socket?.close() }
                socket = null
                core.value.end()
                if (!running) break
                if (text.isNotEmpty()) set(Link.ERROR, text)
                if (SystemClock.elapsedRealtime() - t0 > 60000) wait = 2000L
                val until = SystemClock.elapsedRealtime() + maxOf(wait, pause)
                if (text.isNotEmpty()) while (running && SystemClock.elapsedRealtime() < until) {
                    if (queue.poll(until - SystemClock.elapsedRealtime(), TimeUnit.MILLISECONDS) is Event.Command) messages.tryEmit("Brak połączenia z SUPLA")
                }
                wait = minOf(wait * 2, 30000L)
            }
        }

        /** Jedno polaczenie. Zwraca powod zakonczenia (pusty = polacz od razu ponownie) i najkrotsza przerwe. */
        private fun session(): Pair<String, Long> {
            val n = core.value
            val host = store.server.ifEmpty { discover(store.email) }
            val s = Tls.open(host, 2016, store)
            socket = s
            if (!running) return "" to 0L
            val my = ++gen
            Thread({
                val buf = ByteArray(8192)
                try {
                    val i = s.inputStream
                    while (true) { val k = i.read(buf); if (k < 0) break; queue.put(Event.Data(my, buf.copyOf(k))) }
                } catch (_: Exception) { }
                queue.put(Event.Data(my, null))
            }, "supla-rx").start()
            val name = "Zegarek " + Build.MODEL
            if (!n.begin(store.email, store.guid, store.authKey, name, "Suplik " + BuildConfig.VERSION_NAME, host)) return "Błąd inicjalizacji" to 0L
            val began = SystemClock.elapsedRealtime()
            var lastRx = began
            var registeredAt = 0L
            var shown = -1L
            var listAt = 0L                 // kiedy nadeszla lista kanalow; grupy przychodza zaraz po niej
            var kept = false
            var action = n.actionSeq
            var closed = false
            while (running) {
                val commands = ArrayList<Event.Command>()
                var ev: Event? = queue.poll(200, TimeUnit.MILLISECONDS)
                while (ev != null) {
                    when (ev) {
                        is Event.Data -> if (ev.gen == my) { if (ev.bytes == null) closed = true else { n.feed(ev.bytes); lastRx = SystemClock.elapsedRealtime() } }
                        is Event.Command -> commands += ev
                        Event.Stop -> return "" to 0L
                    }
                    ev = queue.poll()
                }
                val alive = n.step(SystemClock.elapsedRealtime())
                val now = SystemClock.elapsedRealtime()
                for (c in commands) {
                    val why = n.command(c.id, c.op, c.param)
                    messages.tryEmit(why.ifEmpty { "Wysłano" })
                }
                if (commands.isNotEmpty()) n.step(now)
                val out = n.output()
                if (out.isNotEmpty()) { s.outputStream.write(out); s.outputStream.flush() }
                when (n.state) {
                    SuplaNative.REJECTED -> return n.resultText to 10000L
                    SuplaNative.VERSION_ERROR -> return (if (++versionTries > 2) "Nieobsługiwana wersja serwera" else "") to 0L          // starszy serwer: od razu ponownie, z jego wersja protokolu
                    SuplaNative.REGISTERED -> {
                        if (registeredAt == 0L) registeredAt = now
                        if ((n.listComplete || now - registeredAt > 6000) && (n.changes != shown || kept && now - listAt > 5000)) {
                            shown = n.changes
                            if (listAt == 0L) listAt = now
                            val fresh = n.snapshot()
                            val t = if (now - listAt > 5000) fresh else keepGroups(fresh, store.cache)
                            kept = t.length != fresh.length
                            store.cache = t
                            store.cacheTime = System.currentTimeMillis()
                            data.value = parseSnapshot(t)
                            set(Link.OK)
                            loaded.countDown()
                        } else if (shown < 0 && now - registeredAt > 6000) { shown = n.changes; data.value = Snapshot(); set(Link.OK) }
                        if (n.actionSeq != action) {
                            action = n.actionSeq
                            if (n.actionResult != SuplaNative.RESULT_OK) messages.tryEmit("Serwer odrzucił polecenie")
                        }
                    }
                    else -> if (now - began > 20000) return "Serwer nie odpowiada" to 0L
                }
                if (closed || !alive) return "Połączenie przerwane" to 0L
                if (now - lastRx > (n.timeoutSec + 30) * 1000L) return "Serwer przestał odpowiadać" to 0L
            }
            return "" to 0L
        }
    }

    /** Serwer konta na podstawie adresu e-mail, jak w aplikacji SUPLA */
    private fun discover(email: String): String {
        if (store.foundServer.substringBefore(' ') == email) return store.foundServer.substringAfter(' ')
        val c = URL("https://autodiscover.supla.org/users/" + URLEncoder.encode(email, "UTF-8")).openConnection() as HttpURLConnection
        c.connectTimeout = 12000
        c.readTimeout = 12000
        try {
            val host = if (c.responseCode == 200) cleanServer(JSONObject(c.inputStream.bufferedReader().readText()).optString("server")) else ""
            if (host.isEmpty()) throw NoServer()
            store.foundServer = "$email $host"
            return host
        } finally { c.disconnect() }
    }
    private class NoServer : Exception()

    private fun describe(e: Exception): String = when (e) {
        is NoServer -> "Nie znaleziono serwera dla tego adresu. Wpisz go w ustawieniach."
        is UnknownHostException -> "Brak internetu albo zły adres serwera"
        is SocketTimeoutException, is ConnectException -> "Serwer nie odpowiada"
        is CertificateChanged -> "Certyfikat serwera się zmienił. Sprawdź ustawienia połączenia."
        else -> "Błąd połączenia: " + (e.message ?: e.javaClass.simpleName)
    }

    companion object {
        private val core = lazy { SuplaNative() }
        @Volatile private var one: Supla? = null
        fun get(ctx: Context) = one ?: synchronized(this) { one ?: Supla(Store(ctx.applicationContext)).also { one = it } }
    }
    val settings get() = store
}
