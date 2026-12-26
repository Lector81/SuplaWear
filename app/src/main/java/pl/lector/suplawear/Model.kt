package pl.lector.suplawear

import java.text.Collator
import java.util.Locale

/** Rodzaje kanalow i polecenia: te same numery co w channels.h */
object Kind { const val READONLY = 0; const val GATE = 1; const val LOCK = 2; const val SWITCH = 3; const val SHUTTER = 4; const val VALVE = 5; const val HVAC = 6 }
object Op { const val HOLD = 0; const val A = 1; const val B = 2; const val STOP = 4; const val SET = 5; const val TEMP = 6; const val MANUAL = 7; const val PROGRAM = 8 }
object Gate { const val CLOSED = 1; const val OPEN = 2; const val MIXED = 3 }       // MIXED tylko w grupie

data class Location(val id: Int, val name: String)

data class Channel(
    val id: Int, val location: Int, val func: Int, val kind: Int, val icon: Int, val color: Int,
    val online: Boolean, val on: Boolean, val gate: Int, val level: Int, val slider: Boolean,
    val temp10: Int?, val set10: Int?, val setTo10: Int, val dual: Boolean, val mode: Int,
    val name: String, val kindName: String, val state: String,
    /** Odczyt licznika przypisanego do przekaznika, np. "125,4 kWh" */
    val usage: String = "",
    /** Pomiary i stany kanalow przypisanych do tego kanalu */
    val details: List<String> = emptyList(),
) {
    /** Grupa kanalow: ujemny numer, w details jej sklad ze stanami */
    val group: Boolean get() = id < 0
    /** Grupa: wlaczona (otwarta) tylko czesc kanalow */
    val partly: Boolean get() = group && mode and 1 != 0
    /** Grupa: kanaly maja rozne poziomy, level to srednia */
    val uneven: Boolean get() = group && mode and 2 != 0
    /** Druga linia na liscie */
    val summary: String get() = when {
        !online -> "Offline"
        kind == Kind.HVAC -> listOfNotNull(temp10?.let { tempText(it) + "°C" }, set10?.takeIf { mode != 0 }?.let { "zad. " + setText(it) }, state.takeIf { temp10 == null || mode == 0 })
            .joinToString(", ")
        usage.isNotEmpty() -> (if (on) "Wł. " else "Wył. ") + usage          // pelne slowo nie miesci sie obok liczby
        else -> state
    }
    fun setText(v: Int) = if (dual) tempText(v) + "-" + tempText(v + setTo10 - (set10 ?: 0)) + "°" else tempText(v) + "°"
}

data class Snapshot(val locations: List<Location> = emptyList(), val channels: List<Channel> = emptyList(), val groups: List<Channel> = emptyList()) {
    fun find(id: Int) = (if (id < 0) groups else channels).firstOrNull { it.id == id }
}
data class Section(val location: Location, val channels: List<Channel>)

fun tempText(v: Int): String = (if (v < 0) "-" else "") + Math.abs(v) / 10 + "," + Math.abs(v) % 10

/** Format opisany w wear_core.cpp; uszkodzone wiersze sa pomijane */
fun parseSnapshot(text: String): Snapshot {
    val locations = ArrayList<Location>()
    val channels = ArrayList<Channel>()
    val groups = ArrayList<Channel>()
    for (line in text.split('\n')) {
        val f = line.split('\u001f')
        if (f[0] == "L" && f.size == 3) f[1].toIntOrNull()?.let { locations += Location(it, f[2]) }
        if (f[0] != "C" && f[0] != "G" || f.size != 24) continue
        val n = (1..18).map { f[it].toIntOrNull() ?: Int.MIN_VALUE }
        if (n.any { it == Int.MIN_VALUE }) continue
        fun i(k: Int) = n[k - 1]
        (if (f[0] == "G") groups else channels) += Channel(
            i(1), i(2), i(3), i(4), i(5), i(6), i(7) != 0, i(8) != 0, i(9), i(10), i(11) != 0,
            if (i(12) != 0) i(13) else null, if (i(14) != 0) i(15) else null, i(16), i(17) != 0, i(18), f[19], f[20], f[21], f[22], f[23].split('\u001e').filter { it.isNotEmpty() },
        )
    }
    return Snapshot(locations, channels, groups)
}

/** Grupy przychodza z serwera na koncu. Dopoki ich nie ma, zostaja te z poprzedniej listy, zeby nie znikaly z ekranu i kafelka. */
fun keepGroups(now: String, before: String): String =
    if (now.startsWith("G\u001f") || "\nG\u001f" in now) now else now + before.split('\n').filter { it.startsWith("G\u001f") }.joinToString("") { it + "\n" }

/** Najpierw pozycje ustawione przez uzytkownika, potem nowe (jeszcze nieustawione) w kolejnosci domyslnej */
fun <T> ordered(items: List<T>, order: List<Int>, id: (T) -> Int, default: Comparator<T>): List<T> {
    val pos = order.withIndex().associate { (i, v) -> v to i }
    val (known, fresh) = items.partition { id(it) in pos }
    return known.sortedBy { pos.getValue(id(it)) } + fresh.sortedWith(default)
}

private val collator: Collator = Collator.getInstance(Locale("pl"))
/** Domyslnie: bramy i drzwi, potem swiatla, rolety, zawory, termostaty, na koncu czujniki; w grupie alfabetycznie */
val defaultChannels: Comparator<Channel> = compareBy<Channel> { if (it.kind == Kind.READONLY) 99 else it.kind }.thenComparator { a, b -> collator.compare(a.name, b.name) }
val defaultLocations: Comparator<Location> = Comparator { a, b -> collator.compare(a.name, b.name) }

fun sections(s: Snapshot, locationOrder: List<Int>, channelOrder: (Int) -> List<Int>): List<Section> {
    val by = s.channels.groupBy { it.location }
    val known = s.locations.map { it.id }.toSet()
    val all = s.locations + by.keys.filter { it !in known }.map { Location(it, "Lokalizacja $it") }
    return ordered(all.filter { it.id in by }, locationOrder, { it.id }, defaultLocations)
        .map { l -> Section(l, ordered(by.getValue(l.id), channelOrder(l.id), { it.id }, defaultChannels)) }
}

/** Kafelek: pierwsze kanaly, ktorymi da sie sterowac, w kolejnosci z aplikacji */
fun tileChannels(s: List<Section>, max: Int = 4): List<Channel> = s.flatMap { it.channels }.filter { it.kind != Kind.READONLY }.take(max)

/** Miejsca na kafelku: zapisany wybor (0 = puste) albo, gdy go nie ma, pierwsze kanaly do sterowania */
fun tileSlots(s: List<Section>, saved: List<Int>, groups: List<Channel> = emptyList(), max: Int = 4): List<Channel?> {
    if (saved.isEmpty()) return tileChannels(s, max).let { l -> List(max) { l.getOrNull(it) } }
    val by = (s.flatMap { it.channels } + groups).associateBy { it.id }
    return List(max) { by[saved.getOrNull(it) ?: 0] }
}
/** Kanal w miejscu slot (0 = puste); wybrany juz gdzie indziej zamienia sie miejscami */
fun tilePick(now: List<Int>, slot: Int, id: Int): List<Int> {
    val l = now.toMutableList()
    val other = if (id == 0) -1 else l.indexOf(id)
    if (other >= 0) l[other] = l[slot]
    l[slot] = id
    return l
}
/** Odczyt na kafelek: czujniki i temperatura termostatu. Bram, swiatel itd. nie, bo nieaktualny stan wprowadzalby w blad. */
val Channel.reading: String? get() = when {
    kind == Kind.READONLY -> if (online) state.ifEmpty { "?" } else "Offline"
    kind == Kind.HVAC && temp10 != null -> if (online) tempText(temp10) + " °C" else "Offline"
    else -> null
}
/** "11:40", a z innego dnia "24.12, 11:40" */
fun readingTime(at: Long, now: Long, zone: java.time.ZoneId): String {
    val t = java.time.Instant.ofEpochMilli(at).atZone(zone)
    val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate() == t.toLocalDate()
    return t.format(java.time.format.DateTimeFormatter.ofPattern(if (today) "H:mm" else "d.MM, H:mm"))
}

/** Ikona rodzaju kanalu bez jego stanu (numery z icons.h): kafelek nie zna biezacego stanu */
fun tileIcon(icon: Int): Int = when (icon) { in 0..2 -> 0; in 3..5 -> 3; 6, 7 -> 6; 8, 9 -> 9; in 11..13 -> 11; else -> icon.coerceIn(0, 21) }

/** Grupy wedlug lokalizacji, w tej samej kolejnosci co kanaly */
fun groupSections(s: Snapshot, locationOrder: List<Int>) = sections(Snapshot(s.locations, s.groups), locationOrder) { emptyList() }

fun <T> List<T>.moved(from: Int, by: Int): List<T> {
    val to = from + by
    if (from !in indices || to !in indices) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/** "https://svr1.supla.org/" -> "svr1.supla.org" */
fun cleanServer(s: String) = s.trim().lowercase().removePrefix("https://").removePrefix("http://").substringBefore('/').substringBefore(':').replace(" ", "")
fun cleanEmail(s: String) = s.replace(" ", "").trim()
