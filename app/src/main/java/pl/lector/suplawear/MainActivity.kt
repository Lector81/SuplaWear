package pl.lector.suplawear

import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var supla: Supla

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        supla = Supla.get(this)
        // Ekrany przykladowe (test w emulatorze): adb shell am start -n pl.lector.suplawear/.MainActivity --es demo lista
        val demo = intent.getStringExtra("demo")
        if (demo != null) { supla.demo = true; supla.data.value = demoData(); supla.status.value = Status(Link.OK) }
        // Tylko w emulatorze: polaczenie z serwerem testowym (tests/ekrany.sh)
        if (Build.HARDWARE == "ranchu") intent.getStringExtra("email")?.let { supla.settings.email = it; supla.settings.server = intent.getStringExtra("server") ?: "" }
        setContent { App(supla, demo) }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { supla.messages.collect { Toast.makeText(this@MainActivity, it, Toast.LENGTH_SHORT).show() } }
        }
    }
    override fun onStart() { super.onStart(); supla.start() }
    override fun onStop() { super.onStop(); supla.stop() }
}
