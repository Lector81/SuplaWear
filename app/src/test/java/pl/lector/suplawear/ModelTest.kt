package pl.lector.suplawear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelTest {
    private fun row(id: Int, loc: Int, kind: Int, name: String) = "C|$id|$loc|140|$kind|9|0|1|0|0|-1|0|0|0|0|0|0|0|0|$name|Światło|Wyłączone||"
    private fun s(vararg l: String) = parseSnapshot(l.joinToString("\n").replace('|', '\u001f') + "\n")
    private val snap = s("L|1|Żoliborz", "L|2|Ala", "L|3|Pusta", row(10, 1, 3, "Żyrandol"), row(11, 1, 3, "Lampa"), row(12, 1, 1, "Zjazd"), row(13, 2, 0, "Czujnik"), row(14, 9, 3, "Obcy"))

    @Test fun parsing() {
        assertEquals(5, snap.channels.size)
        assertEquals(0, s("C|1|2", "xyz", "C|a" + "|1".repeat(22)).channels.size)
        val h = s("C|5|1|420|6|15|3|1|1|0|-1|0|1|208|1|215|215|0|1|Ogrzewanie|Termostat|Grzeje||Podłoga: 27,5 °C\u001ePompa pracuje").channels[0]
        assertEquals("20,8°C, zad. 21,5°", h.summary)
        assertEquals(listOf("Podłoga: 27,5 °C", "Pompa pracuje"), h.details)
        val m = s(row(10, 1, 3, "Lampa").dropLast(1) + "125,4 kWh|Moc 850 W").channels[0]
        assertEquals("Wył. 125,4 kWh", m.summary)
        assertEquals(listOf("Moc 850 W"), m.details)
        assertEquals("Wyłączone", snap.channels[0].summary)
        assertEquals(0, snap.channels[0].details.size)
        assertNull(snap.channels[0].temp10)
        assertEquals("-0,5", tempText(-5))
    }
    @Test fun defaultOrder() {
        val x = sections(snap, emptyList()) { emptyList() }
        assertEquals(listOf("Ala", "Lokalizacja 9", "Żoliborz"), x.map { it.location.name })        // pusta lokalizacja niewidoczna, polskie litery na miejscu
        assertEquals(listOf("Zjazd", "Lampa", "Żyrandol"), x[2].channels.map { it.name })
    }
    @Test fun userOrder() {
        val x = sections(snap, listOf(1, 77)) { if (it == 1) listOf(10) else emptyList() }
        assertEquals(listOf(1, 2, 9), x.map { it.location.id })                                    // nowe lokalizacje na koncu
        assertEquals(listOf(10, 12, 11), x[0].channels.map { it.id })
        assertEquals(listOf(2, 1, 3), listOf(1, 2, 3).moved(0, 1))
        assertEquals(listOf(1, 2, 3), listOf(1, 2, 3).moved(2, 1))
    }
    @Test fun addresses() {
        assertEquals("svr1.supla.org", cleanServer(" https://SVR1.supla.org:2016/x "))
        assertEquals("ja@dom.pl", cleanEmail("ja@ dom.pl "))
    }
    @Test fun tile() {
        val x = sections(snap, listOf(1)) { emptyList() }
        assertEquals(listOf(12, 11, 10, 14), tileChannels(x).map { it.id })                         // bez czujnikow
        assertEquals(listOf(12, 11), tileChannels(x, 2).map { it.id })
        assertEquals(tileIcon(0), tileIcon(2))
        assertEquals(15, tileIcon(15))
    }
    @Test fun groups() {
        val g = "G|-7|2|140|3|9|4|1|1|0|-1|0|0|0|0|0|0|0|1|Światła|Światło|Włączone 1 z 2||Ala: Włączone\u001eOla: Wyłączone"
        val x = s("L|1|Wjazd", "L|2|Ala", row(10, 1, 3, "Lampa"), g)
        assertEquals(listOf(10), x.channels.map { it.id })
        val c = x.find(-7)!!
        assertEquals(listOf(true, true, false), listOf(c.group, c.partly, c.uneven))
        assertEquals("Włączone 1 z 2", c.summary)
        assertEquals(listOf("Ala: Włączone", "Ola: Wyłączone"), c.details)
        assertEquals(listOf("Wjazd"), sections(x, emptyList()) { emptyList() }.map { it.location.name })       // grupy nie mieszaja sie z kanalami
        assertEquals(listOf("Ala"), groupSections(x, emptyList()).map { it.location.name })
        assertEquals(listOf(-7, 10, null, null), tileSlots(sections(x, emptyList()) { emptyList() }, listOf(-7, 10, -8, 0), x.groups).map { it?.id })
        val old = ("L|1|Wjazd\n$g\n").replace('|', '\u001f')
        val fresh = ("L|1|Nowa\n").replace('|', '\u001f')
        assertEquals(1, parseSnapshot(keepGroups(fresh, old)).groups.size)
        assertEquals("Nowa", parseSnapshot(keepGroups(fresh, old)).locations.single().name)
        assertEquals(old, keepGroups(old, old + old))
    }
    @Test fun updates() {
        assertEquals(listOf(true, false, true, false, false), listOf(newer("0.10.0", "0.9.1"), newer("0.4.0", "0.4.0"), newer("1.0", "0.9.9"), newer("0.4", "0.4.0"), newer("", "0.4.0")))
        assertEquals("0.3.2", versionFromTag("https://github.com/Lector81/SuplaWear/releases/tag/v0.3.2"))
        assertEquals(null, versionFromTag("https://github.com/Lector81/SuplaWear/releases"))
        val md = "# Zmiany\n\nWstep.\n\n## 0.5.0\n\n- **Nowe** `x`\n\n## 0.4.1\n\n- Poprawka [a](http://b)\n\n## 0.4.0\n\n- Stare\n"
        assertEquals("• Nowe x\n• Poprawka a", notesSince(md, "0.4.0"))
    }
    @Test fun tileChoice() {
        val x = sections(snap, listOf(1)) { emptyList() }
        assertEquals(listOf(12, 11, 10, 14), tileSlots(x, emptyList()).map { it?.id })               // bez wyboru: jak dotad
        assertEquals(listOf(13, null, 12, null), tileSlots(x, listOf(13, 0, 12, 999)).map { it?.id })     // czujnik, puste i usuniety kanal
        assertEquals(listOf(12, 13, 10, 14), tilePick(listOf(12, 11, 10, 14), 1, 13))
        assertEquals(listOf(10, 11, 12, 14), tilePick(listOf(12, 11, 10, 14), 0, 10))
        assertEquals(listOf(12, 0, 0, 14), tilePick(listOf(12, 0, 10, 14), 2, 0))
        val d = demoData().channels.associateBy { it.id }
        assertEquals(listOf("-2,5 °C", "20,8 °C", null, null), listOf(9, 7, 1, 4).map { d.getValue(it).reading })
        val z = java.time.ZoneId.of("Europe/Warsaw")
        val at = java.time.ZonedDateTime.of(2026, 12, 24, 11, 5, 0, 0, z).toInstant().toEpochMilli()
        assertEquals("11:05", readingTime(at, at + 3_600_000, z))
        assertEquals("24.12, 11:05", readingTime(at, at + 86_400_000, z))
    }
}
