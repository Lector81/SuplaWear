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
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture

/**
 * Kafelek: do 4 kanalow w kolejnosci z aplikacji. Dotkniecie tylko otwiera strone kanalu, niczym nie steruje.
 * Stanu nie pokazuje, bo polaczenie dziala tylko przy otwartej aplikacji i bylby nieaktualny.
 */
class ChannelsTile : TileService() {
    override fun onTileRequest(request: RequestBuilders.TileRequest): ListenableFuture<Tile> {
        val supla = Supla.get(this)
        val store = supla.settings
        val list = if (store.email.isEmpty()) emptyList() else tileChannels(sections(parseSnapshot(store.cache), store.order("loc")) { store.order("ch$it") })
        val screen = request.deviceConfiguration.screenWidthDp.takeIf { it > 0 } ?: 192
        val root = if (list.isEmpty()) empty(if (store.email.isEmpty()) "Otwórz aplikację i ustaw połączenie z SUPLA" else "Otwórz aplikację, żeby wczytać kanały") else grid(list, screen)
        return now(Tile.Builder().setResourcesVersion(RES).setTileTimeline(Timeline.fromLayoutElement(root)).build())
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

    private fun cell(c: Channel, w: Float, h: Float): L.LayoutElement = L.Box.Builder().setWidth(dp(w)).setHeight(dp(h))
        .setModifiers(
            M.Modifiers.Builder()
                .setBackground(M.Background.Builder().setColor(argb(CARD)).setCorner(M.Corner.Builder().setRadius(dp(18f)).build()).build())
                .setPadding(M.Padding.Builder().setStart(dp(5f)).setEnd(dp(5f)).build())
                .setSemantics(M.Semantics.Builder().setContentDescription("Otwórz sterowanie: ${c.name}").build())
                .setClickable(open("c${c.id}", c.id)).build(),
        )
        .addContent(
            L.Column.Builder()
                .addContent(
                    L.Image.Builder().setResourceId("i${tileIcon(c.icon)}").setWidth(dp(22f)).setHeight(dp(22f))
                        .setColorFilter(L.ColorFilter.Builder().setTint(argb(GREEN)).build()).build(),
                )
                .addContent(text(c.name, 11f, 2)).build(),
        ).build()

    private fun empty(t: String): L.LayoutElement = L.Box.Builder().setWidth(expand()).setHeight(expand())
        .setModifiers(M.Modifiers.Builder().setPadding(M.Padding.Builder().setAll(dp(28f)).build()).setClickable(open("app", null)).build())
        .addContent(text(t, 14f, 4)).build()

    private fun text(t: String, size: Float, lines: Int) = L.Text.Builder().setText(t).setMaxLines(lines).setOverflow(L.TEXT_OVERFLOW_ELLIPSIZE_END)
        .setMultilineAlignment(L.TEXT_ALIGN_CENTER).setFontStyle(L.FontStyle.Builder().setSize(sp(size)).setColor(argb(0xFFFFFFFF.toInt())).build()).build()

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
        /** Po zmianach w aplikacji: nowa lista, kolejnosc albo konto. Na telefonie nie ma kafelkow, stad runCatching. */
        fun refresh(ctx: Context) { runCatching { TileService.getUpdater(ctx).requestUpdate(ChannelsTile::class.java) } }
    }
}
