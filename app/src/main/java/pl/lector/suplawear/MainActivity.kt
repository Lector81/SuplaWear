package pl.lector.suplawear

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var supla: Supla
    private val open = MutableStateFlow<Int?>(null)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        supla = Supla.get(this)
        // Ekrany przykladowe (test w emulatorze): adb shell am start -n pl.lector.suplawear/.MainActivity --es demo lista
        val demo = intent.getStringExtra("demo")
        if (demo != null) { supla.demo = true; supla.data.value = demoData(); supla.status.value = Status(Link.OK); if (demo == "update") Updater.state.value = Updater.State.Available(Release("0.6.1", "• Przykładowy opis zmian")) }
        // Tylko w emulatorze: polaczenie z serwerem testowym (tests/ekrany.sh)
        if (Build.HARDWARE == "ranchu") intent.getStringExtra("email")?.let { supla.settings.email = it; supla.settings.server = intent.getStringExtra("server") ?: ""; intent.getStringExtra("tile")?.let { t -> supla.settings.tile = t.split(',').map { it.toInt() } } }
        if (state == null) openChannel(intent)          // po odtworzeniu ekranu nie otwieraj kanalu drugi raz
        setContent { App(supla, demo, open) }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { supla.messages.collect { Toast.makeText(this@MainActivity, it, Toast.LENGTH_SHORT).show() } }
        }
    }
    override fun onStart() { super.onStart(); supla.start(); if (!supla.demo) Updater.onStart(this, supla.settings) }
    override fun onStop() { super.onStop(); supla.stop(); ChannelsTile.refresh(this) }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); openChannel(intent) }
    private fun openChannel(i: Intent) { i.getStringExtra(ChannelsTile.CHANNEL)?.toIntOrNull()?.let { open.value = it } }
}

/** Przycisk edycji po przytrzymaniu kafelka na tarczy. Osobny ekran, bo zegarek czeka na jego wynik. */
class TileConfigActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setResult(RESULT_OK)
        setContent { TileConfig(Supla.get(this)) }
    }
    override fun onStop() { super.onStop(); ChannelsTile.refresh(this) }
}
