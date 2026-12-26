package pl.lector.suplawear

import android.app.Activity
import android.app.AlertDialog
import android.app.RemoteInput
import android.content.ActivityNotFoundException
import android.content.Context
import android.text.InputType
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyColumnDefaults
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.*
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import androidx.wear.input.RemoteInputIntentHelper
import androidx.wear.input.wearableExtender
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private val Green = Color(0xFF2BD453)
private val Grey = Color(0xFF9AA6A0)
private val Card = Color(0xFF1C2421)
private val Red = Color(0xFFFF5A4F)
private val Orange = Color(0xFFFF9F2E)
private val StateColors = listOf(Grey, Green, Red, Orange, Color(0xFFFFD23C), Color(0xFF58CCFF))
internal val Icons = intArrayOf(
    R.drawable.ic_ch_0, R.drawable.ic_ch_1, R.drawable.ic_ch_2, R.drawable.ic_ch_3, R.drawable.ic_ch_4, R.drawable.ic_ch_5, R.drawable.ic_ch_6, R.drawable.ic_ch_7,
    R.drawable.ic_ch_8, R.drawable.ic_ch_9, R.drawable.ic_ch_10, R.drawable.ic_ch_11, R.drawable.ic_ch_12, R.drawable.ic_ch_13, R.drawable.ic_ch_14, R.drawable.ic_ch_15,
    R.drawable.ic_ch_16, R.drawable.ic_ch_17, R.drawable.ic_ch_18, R.drawable.ic_ch_19, R.drawable.ic_ch_20, R.drawable.ic_ch_21,
)
private fun Channel.tint() = if (!online) Grey else StateColors.getOrElse(color) { Grey }

@Composable
fun App(supla: Supla, demo: String?, open: MutableStateFlow<Int?>) {
    MaterialTheme(colors = Colors(primary = Green, onPrimary = Color.Black, secondary = Green, surface = Card, background = Color.Black, error = Red)) {
        val nav = rememberSwipeDismissableNavController()
        SwipeDismissableNavHost(nav, startDestination = "list") {
            composable("list") { ListScreen(supla, nav) }
            composable("channel/{id}") { e -> ChannelScreen(supla, e.arguments?.getString("id")?.toIntOrNull() ?: 0) }
            composable("groups") { GroupsScreen(supla, nav) }
            composable("settings") { SettingsScreen(supla, nav) }
            composable("connection") { ConnectionScreen(supla) }
            composable("tile") { TileScreen(supla) { nav.navigate("tile/$it") } }
            composable("tile/{slot}") { e -> TilePick(supla, e.arguments?.getString("slot")?.toIntOrNull() ?: 0) { nav.popBackStack() } }
            composable("update") { UpdateScreen(supla) }
            composable("order") { OrderMenu(supla, nav) }
            composable("order/locations") { OrderLocations(supla) }
            composable("order/channels/{loc}") { e -> OrderChannels(supla, e.arguments?.getString("loc")?.toIntOrNull() ?: 0) }
        }
        LaunchedEffect(demo) { if (demo != null && demo != "list") nav.navigate(demo) }
        // Kanal wybrany na kafelku; przesuniecie w bok wraca z niego do listy
        LaunchedEffect(open) { open.collect { id -> if (id != null) { open.value = null; nav.popBackStack("list", false); nav.navigate("channel/$id") } } }
    }
}

@Composable
private fun Page(state: ScalingLazyListState = rememberScalingLazyListState(), top: Boolean = false, content: ScalingLazyListScope.() -> Unit) {
    Scaffold(timeText = { TimeText() }, positionIndicator = { PositionIndicator(state) }, vignette = { Vignette(VignettePosition.TopAndBottom) }) {
        // top: tresc od gory i bez pomniejszania przy krawedziach, zeby sterowanie kanalu miescilo sie na jednym ekranie
        if (top) ScalingLazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 24.dp, bottom = 44.dp), autoCentering = null,
            scalingParams = ScalingLazyColumnDefaults.scalingParams(edgeScale = 1f, edgeAlpha = 1f), content = content)
        else ScalingLazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 36.dp), content = content)
    }
}

@Composable private fun Title(t: String) =
    Text(t, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
@Composable private fun Note(t: String, color: Color = Grey) =
    Text(t, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), textAlign = TextAlign.Center, fontSize = 13.sp, color = color)

@Composable
private fun Item(label: String, second: String? = null, onClick: () -> Unit) = Chip(
    onClick = onClick, modifier = Modifier.fillMaxWidth(), colors = ChipDefaults.secondaryChipColors(backgroundColor = Card),
    label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
    secondaryLabel = second?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Grey) } },
)

// ---------------- Lista ----------------
@Composable
private fun ListScreen(supla: Supla, nav: NavHostController) {
    val data by supla.data.collectAsStateWithLifecycle()
    val status by supla.status.collectAsStateWithLifecycle()
    val store = supla.settings
    var collapsed by remember { mutableStateOf(store.collapsed) }
    val secs = remember(data) { sections(data, store.order("loc")) { store.order("ch$it") } }
    val live = status.link == Link.OK
    val update by Updater.state.collectAsStateWithLifecycle()
    Page {
        (update as? Updater.State.Available)?.let { u ->
            item { Chip(onClick = { nav.navigate("update") }, modifier = Modifier.fillMaxWidth(), colors = ChipDefaults.secondaryChipColors(backgroundColor = Color(0xFF17532A)),
                label = { Text("Nowa wersja ${u.r.version}", maxLines = 1) }, secondaryLabel = { Text("Zobacz, co się zmieniło", maxLines = 1, overflow = TextOverflow.Ellipsis) }) }
        }
        when (status.link) {
            Link.NO_CONFIG -> { item { Title("Suplik") }; item { Note("Supla na zegarku. Podaj adres e-mail konta SUPLA, żeby połączyć zegarek.") }; item { Item("Połączenie") { nav.navigate("connection") } } }
            Link.CONNECTING -> item { Note("Łączenie z SUPLA...") }
            Link.ERROR -> item { Note(status.text, Orange) }
            Link.OK -> if (secs.isEmpty()) item { Note("Brak kanałów. Nadaj uprawnienia do lokalizacji w SUPLA Cloud.") }
        }
        if (status.link != Link.NO_CONFIG && data.groups.isNotEmpty())
            item(key = "groups") { Item("Grupy", groupSections(data, store.order("loc")).flatMap { it.channels }.joinToString { it.name }) { nav.navigate("groups") } }
        if (status.link != Link.NO_CONFIG) for (s in secs) {
            val key = s.location.id.toString()
            val closed = key in collapsed
            item(key = "l$key") {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = if (closed) "Rozwiń" else "Zwiń") {
                        collapsed = if (closed) collapsed - key else collapsed + key
                        store.collapsed = collapsed
                    }.padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(s.location.name, color = Green, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Text(if (closed) "  (${s.channels.size})" else "", color = Grey, fontSize = 13.sp)
                }
            }
            if (!closed) items(s.channels, key = { "c${it.id}" }) { c -> ChannelRow(c, live) { nav.navigate("channel/${c.id}") } }
        }
        item { Spacer(Modifier.height(6.dp)) }
        item { CompactChip(onClick = { nav.navigate("settings") }, colors = ChipDefaults.secondaryChipColors(backgroundColor = Card), label = { Text("Ustawienia") }) }
    }
}

@Composable
private fun ChannelRow(c: Channel, live: Boolean, onClick: () -> Unit) = Chip(
    onClick = onClick, modifier = Modifier.fillMaxWidth(), colors = ChipDefaults.secondaryChipColors(backgroundColor = Card),
    icon = { Icon(painterResource(Icons.getOrElse(c.icon) { R.drawable.ic_ch_18 }), null, Modifier.size(28.dp), tint = if (live) c.tint() else Grey) },
    label = { Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    secondaryLabel = c.summary.takeIf { it.isNotEmpty() }?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (live) c.tint() else Grey) } },
)

// ---------------- Grupy ----------------
@Composable
private fun GroupsScreen(supla: Supla, nav: NavHostController) {
    val data by supla.data.collectAsStateWithLifecycle()
    val status by supla.status.collectAsStateWithLifecycle()
    val secs = remember(data) { groupSections(data, supla.settings.order("loc")) }
    Page {
        item { Title("Grupy") }
        if (secs.isEmpty()) item { Note("Brak grup. Utworzysz je w SUPLA Cloud.") }
        for (s in secs) {
            if (secs.size > 1) item(key = "l${s.location.id}") { SectionName(s.location.name) }
            items(s.channels, key = { "g${it.id}" }) { g -> ChannelRow(g, status.link == Link.OK) { nav.navigate("channel/${g.id}") } }
        }
    }
}

@Composable private fun SectionName(t: String) =
    Text(t, Modifier.fillMaxWidth().padding(vertical = 6.dp), textAlign = TextAlign.Center, color = Green, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)

// ---------------- Strona kanalu albo grupy ----------------
@Composable
private fun ChannelScreen(supla: Supla, id: Int) {
    val data by supla.data.collectAsStateWithLifecycle()
    val status by supla.status.collectAsStateWithLifecycle()
    val c = data.find(id)
    val can = c != null && c.online && status.link == Link.OK
    val readonly = c == null || c.kind == Kind.READONLY
    Page(rememberScalingLazyListState(initialCenterItemIndex = 0), top = !readonly) {
        if (c == null) { item { Note(if (id < 0) "Tej grupy nie ma już na liście." else "Tego kanału nie ma już na liście.") }; return@Page }
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(c.name, Modifier.padding(horizontal = 16.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = if (readonly) 2 else 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(painterResource(Icons.getOrElse(c.icon) { R.drawable.ic_ch_18 }), null, Modifier.size(if (readonly) 38.dp else 30.dp), tint = if (status.link == Link.OK) c.tint() else Grey)
                    if (c.kind == Kind.HVAC && c.temp10 != null) Text(tempText(c.temp10) + " °C", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                }
                val s = if (c.online) c.state else "Offline"
                if (s.isNotEmpty()) Text(s, color = c.tint(), fontSize = if (readonly) 24.sp else 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                if (status.link != Link.OK) Text(if (status.link == Link.CONNECTING) "Łączenie..." else "Brak połączenia", color = Orange, fontSize = 13.sp)
            }
        }
        fun send(op: Int, v: Int = 0) = supla.send(c.id, op, v)
        when (c.kind) {
            // Nazwa przycisku mowi, co sie stanie, a rdzen sprawdza stan jeszcze raz tuz przed wyslaniem
            Kind.GATE -> when (c.gate) {
                Gate.CLOSED -> item { HoldButton("Otwórz", can) { send(Op.A) } }
                Gate.OPEN -> item { HoldButton("Zamknij", can) { send(Op.B) } }
                Gate.MIXED -> { item { HoldButton("Zamknij otwarte", can) { send(Op.B) } }; item { HoldButton("Otwórz zamknięte", can) { send(Op.A) } } }
                else -> {
                    item { HoldButton("Otwórz / zamknij", can) { send(Op.HOLD) } }
                    if (c.group && can) item { Note("Polecenie dostanie każda brama z grupy, bez względu na jej stan.") }
                }
            }
            Kind.LOCK -> item { HoldButton("Otwórz", can) { send(Op.A) } }
            Kind.SWITCH -> item { Choice(can, listOf(Triple("Włącz", c.on && !c.partly) { send(Op.A) }, Triple("Wyłącz", !c.on) { send(Op.B) })) }
            Kind.VALVE -> item { Choice(can, listOf(Triple("Otwórz", c.on && !c.partly) { send(Op.A) }, Triple("Zamknij", !c.on) { send(Op.B) })) }
            Kind.SHUTTER -> item { Choice(can, listOf(Triple("Otwórz", false) { send(Op.A) }, Triple("Stop", false) { send(Op.STOP) }, Triple("Zamknij", false) { send(Op.B) })) }
            Kind.HVAC -> {
                if (c.set10 != null) item { Setpoint(c, can) { send(Op.TEMP, it) } }
                item { Choice(can, listOf(Triple("Wyłącz", c.mode == 0) { send(Op.B) }, Triple("Ręcznie", c.mode == 1) { send(Op.MANUAL) }, Triple("Program", c.mode == 2) { send(Op.PROGRAM) })) }
            }
        }
        if (c.slider) item { Level(c, can) { send(Op.SET, it) } }
        // Kanaly przypisane do tego: licznik przekaznika, dodatkowy termometr i pompa termostatu
        if (c.online && c.usage.isNotEmpty()) item { Text(c.usage, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = StateColors[5]) }
        if (c.group) { item { SectionName("W grupie") }; items(c.details) { d -> Text(d, Modifier.fillMaxWidth().padding(horizontal = 14.dp), textAlign = TextAlign.Center, fontSize = 13.sp, color = Grey) } }
        else if (c.online && c.details.isNotEmpty()) item {
            Text(c.details.joinToString("\n"), Modifier.fillMaxWidth().padding(horizontal = 14.dp), textAlign = TextAlign.Center, fontSize = 13.sp, color = Grey)
        }
    }
}

/** Bramy, furtki i drzwi: trzeba przytrzymac, zeby przypadkowe dotkniecie niczego nie otworzylo */
@Composable
private fun HoldButton(label: String, enabled: Boolean, action: () -> Unit) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val progress = remember { Animatable(0f) }
    val act by rememberUpdatedState(action)
    fun fire() { view.performHapticFeedback(HapticFeedbackConstants.CONFIRM); act() }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(if (enabled) Color(0xFF17532A) else Card)
                .drawBehind { drawRect(Green, size = Size(size.width * progress.value, size.height)) }
                .semantics { role = Role.Button; contentDescription = label; if (enabled) onClick(label) { fire(); true } }
                .pointerInput(enabled) {
                    if (enabled) detectTapGestures(onPress = {
                        val job = scope.launch { progress.animateTo(1f, tween(800, easing = LinearEasing)); fire() }
                        tryAwaitRelease()
                        job.cancel()
                        scope.launch { progress.snapTo(0f) }
                    })
                },
            contentAlignment = Alignment.Center,
        ) { Text(label, fontWeight = FontWeight.SemiBold, color = if (enabled) Color.White else Grey) }
        if (enabled) Text("przytrzymaj", color = Grey, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun Choice(enabled: Boolean, options: List<Triple<String, Boolean, () -> Unit>>) {
    val view = LocalView.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for ((label, active, action) in options) Box(
            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp)).background(if (active) Green else Card)
                .clickable(enabled = enabled, role = Role.Button) { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); action() },
            contentAlignment = Alignment.Center,
        ) { Text(label, fontSize = if (options.size > 2) 12.sp else 15.sp, maxLines = 1, color = if (active) Color.Black else if (enabled) Color.White else Grey, fontWeight = FontWeight.SemiBold) }
    }
}

/** Sciemniacz i roleta. Wartosc wysylana dopiero chwile po ostatniej zmianie. */
@Composable
private fun Level(c: Channel, enabled: Boolean, send: (Int) -> Unit) {
    var want by remember(c.id) { mutableStateOf<Int?>(null) }
    val act by rememberUpdatedState(send)
    LaunchedEffect(want) { val w = want ?: return@LaunchedEffect; delay(800); act(w); delay(20000); want = null }
    LaunchedEffect(c.level) { if (c.level == want) want = null }
    val v = want ?: c.level.coerceAtLeast(0)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text((if (c.kind == Kind.SHUTTER) "Zamknięcie: " else "Jasność: ") + if (want == null && c.level < 0) "nieznane" else if (want == null && c.uneven) "średnio $v%" else "$v%", fontSize = 13.sp, color = if (want != null) StateColors[5] else Grey)
        InlineSlider(
            value = (v + 5) / 10 * 10, onValueChange = { want = it }, valueProgression = 0..100 step 10, enabled = enabled, segmented = false,
            decreaseIcon = { Icon(InlineSliderDefaults.Decrease, "Mniej") }, increaseIcon = { Icon(InlineSliderDefaults.Increase, "Więcej") },
            colors = InlineSliderDefaults.colors(selectedBarColor = Green, backgroundColor = Card),
        )
    }
}

@Composable
private fun Setpoint(c: Channel, enabled: Boolean, send: (Int) -> Unit) {
    val now = c.set10 ?: return
    var want by remember(c.id) { mutableStateOf<Int?>(null) }
    val act by rememberUpdatedState(send)
    LaunchedEffect(want) { val w = want ?: return@LaunchedEffect; delay(900); act(w); delay(15000); want = null }
    LaunchedEffect(now) { if (now == want) want = null }
    val v = want ?: now
    @Composable fun Step(t: String, d: String, by: Int) = Button(
        onClick = { want = (Math.floorDiv(v + by + if (by < 0) 4 else 0, 5) * 5).coerceIn(-500, 1000) }, enabled = enabled, modifier = Modifier.size(48.dp),
        colors = ButtonDefaults.secondaryButtonColors(backgroundColor = Card),
    ) { Text(t, fontSize = 24.sp, modifier = Modifier.semantics { contentDescription = d }) }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Step("−", "Zmniejsz temperaturę", -5)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("zadana", color = Grey, fontSize = 12.sp)
            Text(c.setText(v), fontSize = if (c.dual) 15.sp else 22.sp, fontWeight = FontWeight.SemiBold, color = if (want != null) StateColors[5] else Color.White)
        }
        Step("+", "Zwiększ temperaturę", 5)
    }
}

// ---------------- Ustawienia ----------------
@Composable
private fun SettingsScreen(supla: Supla, nav: NavHostController) {
    val status by supla.status.collectAsStateWithLifecycle()
    val update by Updater.state.collectAsStateWithLifecycle()
    Page {
        item { Title("Ustawienia") }
        item { Item("Połączenie", when (status.link) { Link.OK -> "Połączono"; Link.CONNECTING -> "Łączenie..."; Link.NO_CONFIG -> "Nieustawione"; Link.ERROR -> "Błąd" }) { nav.navigate("connection") } }
        item { Item("Kolejność", "Lokalizacje i kanały") { nav.navigate("order") } }
        item { Item("Kafelek", if (supla.data.value.groups.isEmpty()) "Wybór kanałów" else "Kanały i grupy") { nav.navigate("tile") } }
        item { Item("Aktualizacje", (update as? Updater.State.Available)?.let { "Nowa wersja ${it.r.version}" } ?: "Masz ${BuildConfig.VERSION_NAME}") { nav.navigate("update") } }
        item { Note("Suplik ${BuildConfig.VERSION_NAME} by Lector") }
    }
}

@Composable
private fun UpdateScreen(supla: Supla) {
    val store = supla.settings
    val ctx = LocalContext.current
    val view = LocalView.current
    val s by Updater.state.collectAsStateWithLifecycle()
    var auto by remember { mutableStateOf(store.autoUpdate) }
    val loading = s is Updater.State.Downloading
    DisposableEffect(loading) { view.keepScreenOn = loading; onDispose { view.keepScreenOn = false } }          // zgaszony ekran przerwalby pobieranie
    val installed = "Masz ${BuildConfig.VERSION_NAME}"
    val notes = when (val u = s) {
        is Updater.State.Available -> u.r.notes
        is Updater.State.Confirm -> u.r.notes
        is Updater.State.Failed -> u.r?.notes.orEmpty()
        else -> ""
    }
    Page {
        item { Title("Aktualizacje") }
        fun offer(r: Release) = item { Item("Aktualizuj", "do wersji ${r.version}") { if (!supla.demo) Updater.update(ctx, r) } }
        when (val u = s) {
            Updater.State.Idle -> item { Note(installed) }
            Updater.State.Checking -> item { Note("Sprawdzanie...") }
            Updater.State.Latest -> item { Note("Masz najnowszą wersję ${BuildConfig.VERSION_NAME}", Green) }
            is Updater.State.Available -> { item { Note("Jest nowa wersja ${u.r.version}\n$installed", Green) }; offer(u.r) }
            is Updater.State.NeedPermission -> {
                item { Note("Otwórz ustawienie, przewiń i włącz instalowanie nieznanych aplikacji. Potem wróć tutaj.", Orange) }
                item { Item("Otwórz ustawienie") { Updater.askPermission(ctx, u.r) } }
            }
            is Updater.State.Downloading -> item { Note("Pobieranie ${u.r.version}: ${u.percent}%", StateColors[5]) }
            is Updater.State.Confirm -> { item { Note("Potwierdź instalację na zegarku. Potem otwórz aplikację ponownie.") }; offer(u.r) }
            is Updater.State.Failed -> { item { Note(u.text, Orange) }; u.r?.let { offer(it) } }
        }
        if (s == Updater.State.Idle || s == Updater.State.Latest || (s as? Updater.State.Failed)?.let { it.r == null } == true)
            item { Item("Sprawdź aktualizacje") { if (!supla.demo) Updater.check(store, manual = true) } }
        if (notes.isNotEmpty()) item { Text(notes, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), fontSize = 12.sp, color = Grey) }
        item {
            ToggleChip(
                checked = auto, onCheckedChange = { auto = it; store.autoUpdate = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("Sprawdzaj automatycznie", maxLines = 2) }, secondaryLabel = { Text("raz dziennie", color = Grey) },
                toggleControl = { Icon(ToggleChipDefaults.switchIcon(auto), if (auto) "Włączone" else "Wyłączone") },
                colors = ToggleChipDefaults.toggleChipColors(checkedStartBackgroundColor = Card, checkedEndBackgroundColor = Card, uncheckedStartBackgroundColor = Card, uncheckedEndBackgroundColor = Card, checkedToggleControlColor = Green),
            )
        }
    }
}

@Composable
private fun rememberTextInput(label: String, current: String, onText: (String) -> Unit): () -> Unit {
    val done by rememberUpdatedState(onText)
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) r.data?.let { RemoteInput.getResultsFromIntent(it)?.getCharSequence("t") }?.let { done(it.toString()) }
    }
    return {
        val i = RemoteInputIntentHelper.createActionRemoteInputIntent()
        val input = RemoteInput.Builder("t").setLabel(label).wearableExtender { setEmojisAllowed(false); setInputActionType(EditorInfo.IME_ACTION_DONE) }.build()
        RemoteInputIntentHelper.putRemoteInputsExtra(i, listOf(input))
        try { launcher.launch(i) } catch (_: ActivityNotFoundException) { textDialog(ctx, label, current) { done(it) } }
    }
}

/** Urzadzenie bez klawiatury Wear OS, np. telefon: zwykle okno z polem tekstowym */
private fun textDialog(ctx: Context, label: String, current: String, done: (String) -> Unit) {
    val field = EditText(ctx).apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        setSingleLine()
        setText(current)
        setSelection(text.length)
    }
    val dialog = AlertDialog.Builder(ctx).setTitle(label).setView(field)
        .setPositiveButton("OK") { _, _ -> done(field.text.toString()) }.setNegativeButton("Anuluj", null).create()
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    dialog.show()
    field.requestFocus()
}

@Composable
private fun ConnectionScreen(supla: Supla) {
    val store = supla.settings
    val status by supla.status.collectAsStateWithLifecycle()
    var email by remember { mutableStateOf(store.email) }
    var server by remember { mutableStateOf(store.server) }
    var asking by remember { mutableStateOf(false) }
    val typeEmail = rememberTextInput("Adres e-mail konta SUPLA", email) { email = cleanEmail(it); store.email = email; store.foundServer = ""; supla.restart() }
    val typeServer = rememberTextInput("Serwer, np. svr1.supla.org", server) { server = cleanServer(it); store.server = server; store.foundServer = ""; supla.restart() }
    val host = server.ifEmpty { store.foundServer.substringAfter(' ') }
    Page {
        item { Title("Połączenie") }
        item {
            when (status.link) {
                Link.OK -> Note("Połączono", Green)
                Link.CONNECTING -> Note("Łączenie z SUPLA...")
                Link.ERROR -> Note(status.text, Orange)
                Link.NO_CONFIG -> Note("Najpierw włącz w SUPLA Cloud dodawanie nowych smartfonów (strona Smartfony).")
            }
        }
        item { Item("E-mail konta", email.ifEmpty { "dotknij, żeby wpisać" }) { typeEmail() } }
        item { Item("Serwer", server.ifEmpty { "automatycznie" }) { typeServer() } }
        if (server.isNotEmpty()) item { Item("Serwer automatycznie", "usuń wpisany adres") { server = ""; store.server = ""; supla.restart() } }
        if (host.isNotEmpty() && store.pin(host) != null) item {
            Item(if (asking) "Na pewno? Dotknij ponownie" else "Zaufaj serwerowi od nowa", "serwer ma własny certyfikat") {
                if (asking) { store.setPin(host, null); supla.restart() }
                asking = !asking
            }
        }
        item { Note("Kanały widoczne na zegarku ustawiasz w SUPLA Cloud, przypisując mu identyfikator dostępu.") }
    }
}

// ---------------- Kafelek ----------------
/** Ten sam wybor otwarty z kafelka, bez reszty aplikacji */
@Composable
fun TileConfig(supla: Supla) = MaterialTheme(colors = Colors(primary = Green, onPrimary = Color.Black, secondary = Green, surface = Card, background = Color.Black, error = Red)) {
    val nav = rememberSwipeDismissableNavController()
    SwipeDismissableNavHost(nav, startDestination = "tile") {
        composable("tile") { TileScreen(supla) { nav.navigate("tile/$it") } }
        composable("tile/{slot}") { e -> TilePick(supla, e.arguments?.getString("slot")?.toIntOrNull() ?: 0) { nav.popBackStack() } }
    }
}

@Composable
private fun TileScreen(supla: Supla, pick: (Int) -> Unit) {
    val store = supla.settings
    val data by supla.data.collectAsStateWithLifecycle()
    var saved by remember { mutableStateOf(store.tile) }
    val slots = tileSlots(sections(data, store.order("loc")) { store.order("ch$it") }, saved, data.groups)
    Page {
        item { Title("Kafelek") }
        if (data.channels.isEmpty()) { item { Note("Najpierw otwórz aplikację i poczekaj na listę kanałów.") }; return@Page }
        item { Note(if (saved.isEmpty()) "Teraz: pierwsze kanały z listy. Dotknij, żeby zmienić." else "Dotknij miejsca, żeby zmienić kanał lub grupę.") }
        itemsIndexed(slots) { i, c -> Item(c?.name ?: "Puste", "miejsce ${i + 1}") { pick(i) } }
        if (saved.isNotEmpty()) item { Item("Wybór automatyczny", "pierwsze kanały z listy") { store.tile = emptyList(); saved = emptyList() } }
        item { Note("Czujniki i termostaty pokazują ostatni odczyt. Odświeża się, gdy patrzysz na kafelek.") }
    }
}

@Composable
private fun TilePick(supla: Supla, slot: Int, done: () -> Unit) {
    val store = supla.settings
    val data by supla.data.collectAsStateWithLifecycle()
    val secs = remember(data) { sections(data, store.order("loc")) { store.order("ch$it") } }
    val now = tileSlots(secs, store.tile, data.groups).map { it?.id ?: 0 }
    fun set(id: Int) { if (slot in now.indices) store.tile = tilePick(now, slot, id); done() }
    Page {
        item { Title("Miejsce ${slot + 1}") }
        item { Item("Puste") { set(0) } }
        val groups = groupSections(data, store.order("loc")).flatMap { it.channels }
        for (s in secs + listOfNotNull(Section(Location(0, "Grupy"), groups).takeIf { groups.isNotEmpty() })) {
            item(key = "l${s.location.id}") { SectionName(s.location.name) }
            items(s.channels, key = { "c${it.id}" }) { c ->
                Chip(
                    onClick = { set(c.id) }, modifier = Modifier.fillMaxWidth(), colors = ChipDefaults.secondaryChipColors(backgroundColor = if (now.getOrNull(slot) == c.id) Color(0xFF17532A) else Card),
                    icon = { Icon(painterResource(Icons[tileIcon(c.icon)]), null, Modifier.size(28.dp), tint = Green) },
                    label = { Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }, secondaryLabel = { Text(c.kindName, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Grey) },
                )
            }
        }
    }
}

// ---------------- Kolejnosc ----------------
@Composable
private fun OrderMenu(supla: Supla, nav: NavHostController) {
    val data by supla.data.collectAsStateWithLifecycle()
    val store = supla.settings
    val secs = sections(data, store.order("loc")) { store.order("ch$it") }
    Page {
        item { Title("Kolejność") }
        item { Item("Lokalizacje") { nav.navigate("order/locations") } }
        item { Note("Kanały w lokalizacji:") }
        items(secs) { s -> Item(s.location.name, "kanałów: ${s.channels.size}") { nav.navigate("order/channels/${s.location.id}") } }
    }
}

@Composable
private fun OrderLocations(supla: Supla) {
    val store = supla.settings
    val start = remember { sections(supla.data.value, store.order("loc")) { emptyList() }.map { it.location.id to it.location.name } }
    OrderList("Lokalizacje", start) { store.setOrder("loc", it); supla.data.value = supla.data.value.copy() }
}

@Composable
private fun OrderChannels(supla: Supla, loc: Int) {
    val store = supla.settings
    val start = remember { sections(supla.data.value, emptyList()) { store.order("ch$it") }.firstOrNull { it.location.id == loc }?.channels.orEmpty().map { it.id to it.name } }
    OrderList(supla.data.value.locations.firstOrNull { it.id == loc }?.name ?: "Kanały", start) { store.setOrder("ch$loc", it) }
}

@Composable
private fun OrderList(title: String, start: List<Pair<Int, String>>, save: (List<Int>) -> Unit) {
    var list by remember { mutableStateOf(start) }
    val view = LocalView.current
    fun move(i: Int, by: Int) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); list = list.moved(i, by); save(list.map { it.first }) }
    Page {
        item { Title(title) }
        itemsIndexed(list, key = { _, v -> v.first }) { i, v ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Arrow("▲", "Wyżej: ${v.second}", i > 0) { move(i, -1) }
                Text(v.second, Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                Arrow("▼", "Niżej: ${v.second}", i < list.size - 1) { move(i, 1) }
            }
        }
    }
}

@Composable
private fun Arrow(t: String, d: String, enabled: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(44.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = d }, contentAlignment = Alignment.Center,
) { Text(t, color = if (enabled) Green else Color(0xFF3A4540), fontSize = 16.sp) }
