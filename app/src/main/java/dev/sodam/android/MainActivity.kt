package dev.sodam.android

import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    companion object { const val SHOW_PLAYER = "dev.sodam.android.PLAYER" }
    private val model by viewModels<MusicModel>()
    private var incoming: Intent? = null
    private var checkOnFocus = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) incoming = intent
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.connect()
                while (true) {
                    model.tick()
                    delay(if (model.playing.active) 200L else 800L)
                }
            }
        }
        setContent { SodaApp(model) }
    }

    override fun onStart() {
        super.onStart()
        checkOnFocus = true
    }

    override fun onResume() {
        super.onResume()
        if (android.os.Build.VERSION.SDK_INT >= 36) refreshLiveLyrics.tryEmit(Unit)
    }

    override fun onStop() {
        model.background()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        incoming = intent
        checkOnFocus = true
        if (hasWindowFocus()) consumeLaunch()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && checkOnFocus) consumeLaunch()
    }

    private fun consumeLaunch() {
        checkOnFocus = false
        val entry = incoming
        incoming = null
        when {
            entry?.action == SHOW_PLAYER -> model.foreground(fromPlayer = true)
            entry?.action == Intent.ACTION_SEND && entry.type == "text/plain" ->
                model.foreground(entry.getStringExtra(Intent.EXTRA_TEXT)?.take(4096))
            else -> {
                val clip = if (model.readClipboard) readLink() else null
                model.foreground(clip?.first, clip?.second)
            }
        }
    }

    // Only text, only on foreground entry. Never coerce a content URI or save clipboard contents.
    private fun readLink(): Pair<String, Long>? = runCatching {
        val manager = getSystemService(ClipboardManager::class.java)
        val info = manager.primaryClipDescription ?: return null
        if (!info.hasMimeType("text/plain") || info.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true ||
            model.seenClipboard(info.timestamp)) return null
        val clip = manager.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        val text = clip.getItemAt(0).text?.take(4096)?.toString() ?: return null
        val url = Share.supported(text) ?: return null
        url to clip.description.timestamp
    }.getOrNull()
}
