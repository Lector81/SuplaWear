package pl.lector.suplawear

import android.content.Context
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders as L
import androidx.wear.protolayout.ModifiersBuilders as M
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.tiles.EventBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture

/**
 * Kafelek: do 4 kanalow lub grup, wybranych w aplikacji albo pierwszych z listy. Dotkniecie tylko otwiera strone kanalu, niczym nie steruje.
 * Czujniki i termostaty pokazuja ostatni odczyt z godzina; spojrzenie na kafelek laczy sie na chwile z SUPLA i go odswieza.
 * Stanu bram, swiatel itd. nie pokazuje, bo nieaktualny wprowadzalby w blad.
 */
class ChannelsTile : TileService() {
    override fun onTileRequest(request: RequestBuilders.TileRequest): ListenableFuture<Tile> {
        val supla = Supla.get(this)
        val store = supla.settings
        val list = channels(store)
        val screen = request.deviceConfiguration.screenWidthDp.takeIf { it > 0 } ?: 192
        val root = if (list.isEmpty()) empty(if (store.email.isEmpty()) "Otwórz aplikację i ustaw połączenie z SUPLA" else "Otwórz aplikację, żeby wczytać kanały") else withTime(grid(list, screen), if (list.any { it.reading != null }) store.cacheTime else 0)
        return now(Tile.Builder().setResourcesVersion(RES).setTileTimeline(Timeline.fromLayoutElement(root)).build())
    }

    private fun channels(store: Store): List<Channel> = if (store.email.isEmpty()) emptyList() else
        parseSnapshot(store.cache).let { d -> tileSlots(sections(d, store.order("loc")) { store.order("ch$it") }, store.tile, d.groups) }.filterNotNull()

    /** Kafelek pojawil sie na ekranie. Laczymy sie tylko wtedy, gdy jest co odswiezyc, i nie czesciej niz co minute. */
    override fun onTileEnterEvent(requestParams: EventBuilders.TileEnterEvent) {
        val supla = Supla.get(this)
        val age = System.currentTimeMillis() - supla.settings.cacheTime
        if (age in 0..60_000 || channels(supla.settings).none { it.reading != null }) return
        val app = applicationContext
        Thread({ if (supla.refresh(15_000)) refresh(app) }, "supla-kafelek").start()
    }

    override fun onTileResourcesRequest(request: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> {
        val r = ResourceBuilders.Resources.Builder().setVersion(RES)
        Icons.forEachIndexed { i, id ->
            r.addIdToImageMapping("i$i", ResourceBuilders.ImageResource.Builder().setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(id).build()).build())
        }
        return now(r.build())
    }

    private fun <T> now(v: T): ListenableFuture<T> = CallbackToFutureAdapter.getFuture { it.set(v); "kafelek" }

    /** Dwa w wierszu; wymiary w proporcji do ekranu, zeby rogi miescily sie w okregu */
    private fun grid(list: List<Channel>, screen: Int): L.LayoutElement {
        val w = screen * 0.375f
        val h = screen * 0.31f
        val col = L.Column.Builder()
        list.chunked(2).forEachIndexed { i, pair ->
            if (i > 0) col.addContent(L.Spacer.Builder().setHeight(dp(4f)).build())
            val row = L.Row.Builder()
            pair.forEachIndexed { k, c ->
                if (k > 0) row.addContent(L.Spacer.Builder().setWidth(dp(4f)).build())
                row.addContent(cell(c, if (pair.size == 1) w * 1.4f else w, h))
            }
            col.addContent(row.build())
        }
        return L.Box.Builder().setWidth(expand()).setHeight(expand()).addContent(col.build()).build()
    }

    /** Godzina odczytu pod kanalami */
    private fun withTime(grid: L.LayoutElement, at: Long): L.LayoutElement {
        if (at <= 0) return grid
        val t = "odczyt " + readingTime(at, System.currentTimeMillis(), java.time.ZoneId.systemDefault())
        val bottom = L.Box.Builder().setWidth(expand()).setHeight(expand()).setVerticalAlignment(L.VERTICAL_ALIGN_BOTTOM)
            .setModifiers(M.Modifiers.Builder().setPadding(M.Padding.Builder().setBottom(dp(10f)).build()).build()).addContent(text(t, 11f, 1, GREY)).build()
        return L.Box.Builder().setWidth(expand()).setHeight(expand()).addContent(bottom).addContent(grid).build()
    }

    private fun cell(c: Channel, w: Float, h: Float): L.LayoutElement = L.Box.Builder().setWidth(dp(w)).setHeight(dp(h))
        .setModifiers(
            M.Modifiers.Builder()
                .setBackground(M.Background.Builder().setColor(argb(CARD)).setCorner(M.Corner.Builder().setRadius(dp(18f)).build()).build())
                .setPadding(M.Padding.Builder().setStart(dp(5f)).setEnd(dp(5f)).build())
                .setSemantics(M.Semantics.Builder().setContentDescription(c.reading?.let { "${c.name}: $it" } ?: "Otwórz sterowanie: ${c.name}").build())
                .setClickable(open("c${c.id}", c.id)).build(),
        )
        .addContent(
            c.reading?.let { r ->
                L.Column.Builder().addContent(text(r, if (r.length > 8) 12f else 16f, if (r.length > 8) 2 else 1, READING)).addContent(text(c.name, 11f, if (r.length > 8) 1 else 2)).build()
            } ?: L.Column.Builder()
                .addContent(
                    L.Image.Builder().setResourceId("i${tileIcon(c.icon)}").setWidth(dp(22f)).setHeight(dp(22f))
                        .setColorFilter(L.ColorFilter.Builder().setTint(argb(GREEN)).build()).build(),
                )
                .addContent(text(c.name, 11f, 2)).build(),
        ).build()

    private fun empty(t: String): L.LayoutElement = L.Box.Builder().setWidth(expand()).setHeight(expand())
        .setModifiers(M.Modifiers.Builder().setPadding(M.Padding.Builder().setAll(dp(28f)).build()).setClickable(open("app", null)).build())
        .addContent(text(t, 14f, 4)).build()

    private fun text(t: String, size: Float, lines: Int, color: Int = 0xFFFFFFFF.toInt()) = L.Text.Builder().setText(t).setMaxLines(lines).setOverflow(L.TEXT_OVERFLOW_ELLIPSIZE_END)
        .setMultilineAlignment(L.TEXT_ALIGN_CENTER).setFontStyle(L.FontStyle.Builder().setSize(sp(size)).setColor(argb(color)).build()).build()

    private fun open(id: String, channel: Int?): M.Clickable {
        val a = ActionBuilders.AndroidActivity.Builder().setPackageName(packageName).setClassName(MainActivity::class.java.name)
        if (channel != null) a.addKeyToExtraMapping(CHANNEL, ActionBuilders.AndroidStringExtra.Builder().setValue(channel.toString()).build())
        return M.Clickable.Builder().setId(id).setOnClick(ActionBuilders.LaunchAction.Builder().setAndroidActivity(a.build()).build()).build()
    }

    companion object {
        const val CHANNEL = "channel"
        private const val RES = "1"          // podniesc po zmianie obrazkow
        private const val CARD = 0xFF1C2421.toInt()
        private const val GREEN = 0xFF2BD453.toInt()
        private const val GREY = 0xFF9AA6A0.toInt()
        private const val READING = 0xFF58CCFF.toInt()
        /** Po zmianach w aplikacji: nowa lista, kolejnosc albo konto. Na telefonie nie ma kafelkow, stad runCatching. */
        fun refresh(ctx: Context) { runCatching { TileService.getUpdater(ctx).requestUpdate(ChannelsTile::class.java) } }
    }
}
