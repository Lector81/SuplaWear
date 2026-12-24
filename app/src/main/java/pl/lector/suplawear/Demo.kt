package pl.lector.suplawear

/** Wymyslone kanaly do podgladu ekranow bez konta SUPLA */
fun demoData(): Snapshot {
    fun c(id: Int, loc: Int, kind: Int, icon: Int, color: Int, name: String, kindName: String, state: String, on: Boolean = false, gate: Int = 0,
          level: Int = -1, temp: Int? = null, set: Int? = null, mode: Int = 0, online: Boolean = true, usage: String = "", details: List<String> = emptyList()) =
        Channel(id, loc, 0, kind, icon, color, online, on, gate, level, level >= 0, temp, set, set ?: 0, false, mode, name, kindName, state, usage, details)
    return Snapshot(
        listOf(Location(1, "Wjazd"), Location(2, "Parter"), Location(3, "Ogród")),
        listOf(
            c(1, 1, Kind.GATE, 0, 1, "Brama wjazdowa", "Brama wjazdowa", "Zamknięta", gate = Gate.CLOSED),
            c(2, 1, Kind.GATE, 5, 2, "Garaż", "Brama garażowa", "Otwarta", gate = Gate.OPEN),
            c(3, 1, Kind.LOCK, 6, 1, "Furtka", "Furtka", "Zamknięta", gate = Gate.CLOSED),
            c(4, 2, Kind.SWITCH, 8, 4, "Salon", "Ściemniacz", "Włączone 60%", on = true, level = 60),
            c(5, 2, Kind.SWITCH, 9, 0, "Kuchnia", "Światło", "Wyłączone"),
            c(6, 2, Kind.SHUTTER, 12, 3, "Roleta taras", "Roleta", "Zamknięte 40%", level = 40),
            c(7, 2, Kind.HVAC, 15, 3, "Ogrzewanie", "Termostat", "Grzeje", on = true, temp = 208, set = 215, mode = 1, details = listOf("Podłoga: 27,5 °C", "Pompa pracuje")),
            c(8, 3, Kind.VALVE, 14, 3, "Podlewanie", "Zawór", "Zamknięty"),
            c(9, 3, Kind.READONLY, 16, 5, "Na zewnątrz", "Termometr", "-2,5 °C", temp = -25),
            c(10, 3, Kind.SWITCH, 10, 0, "Pompa", "Pompa", "Offline", online = false),
            c(11, 2, Kind.SWITCH, 10, 4, "Pralka", "Gniazdko", "Włączone", on = true, usage = "125,4 kWh", details = listOf("Moc 850 W", "231 V", "3,68 A")),
        ),
    )
}
