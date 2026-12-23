package dev.sodam.android

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.Player
import androidx.core.content.edit

private const val ENABLED = "liveLyrics"
private const val CHANNEL = "sodam.lyrics"
private const val NOTIFICATION = 604
private fun Context.settings() = getSharedPreferences("listening", Context.MODE_PRIVATE)

internal fun shortLine(text: String): String {
    val count = text.codePointCount(0, text.length)
    return text.substring(0, text.offsetByCodePoints(0, minOf(count, 5)))
}

@Composable
fun LiveSwitch() {
    if (Build.VERSION.SDK_INT < 36) return
    val context = LocalContext.current
    val prefs = remember(context) { context.settings() }
    var enabled by remember { mutableStateOf(prefs.getBoolean(ENABLED, false)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == ENABLED) enabled = prefs.getBoolean(ENABLED, false)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun enable() {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.canPostPromotedNotifications() && manager.areNotificationsEnabled()) {
            prefs.edit { putBoolean(ENABLED, true) }
            Toast.makeText(context, "播放時顯示即時歌詞，狀態列樣式由系統決定。", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "請在系統允許即時更新，回來再開啟即時歌詞。", Toast.LENGTH_LONG).show()
            val settings = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            runCatching { context.startActivity(settings) }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) enable()
        else Toast.makeText(context, "未允許通知，保留原本的媒體控制。", Toast.LENGTH_SHORT).show()
    }
    TextButton(onClick = {
        when {
            enabled -> prefs.edit { putBoolean(ENABLED, false) }
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED -> enable()
            else -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }) { Text(if (enabled) "關閉即時歌詞" else "即時歌詞", maxLines = 1) }
}

class StopLyrics : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.settings().edit { putBoolean(ENABLED, false) }
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION)
    }
}

// MediaStyle remains owned by Media3. The user can separately follow time-sensitive lyric lines.
@RequiresApi(36)
internal class LiveLyrics(private val context: Context, private val player: Player,
                          private val open: PendingIntent) : Player.Listener, SharedPreferences.OnSharedPreferenceChangeListener {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val prefs = context.settings()
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = Runnable { update() }
    private val stop = PendingIntent.getBroadcast(context, 0, Intent(context, StopLyrics::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private var last: Pair<String, String>? = null

    init {
        prefs.registerOnSharedPreferenceChangeListener(this)
        player.addListener(this)
    }

    override fun onEvents(player: Player, events: Player.Events) = update()

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        if (key == ENABLED) update()
    }

    private fun hide() {
        if (last != null) manager.cancel(NOTIFICATION)
        last = null
    }

    private fun update() {
        handler.removeCallbacks(refresh)
        val item = player.currentMediaItem
        if (!prefs.getBoolean(ENABLED, false) || !player.isPlaying || item == null ||
            !Share.isId(item.mediaId) || !manager.canPostPromotedNotifications() ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            hide()
            return
        }
        val lines = Catalog.details.value[item.mediaId]?.lines.orEmpty()
        if (lines.isEmpty()) {
            hide()
            return
        }
        val position = player.currentPosition
        val index = lines.activeLine(position)
        val title = item.mediaMetadata.title.toString()
        val line = lines.getOrNull(index)?.text ?: "前奏"
        val key = item.mediaId to line
        if (key != last) {
            if (last == null) {
                manager.createNotificationChannel(NotificationChannel(CHANNEL, "即時歌詞",
                    NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null) })
            }
            val notification = Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_note)
                .setContentTitle(title).setContentText(line)
                .setStyle(Notification.BigTextStyle().bigText(line))
                .setShortCriticalText(shortLine(if (index < 0) title else line))
                .setOnlyAlertOnce(true).setOngoing(true).setShowWhen(false)
                .setContentIntent(open).setDeleteIntent(stop)
                .addAction(Notification.Action.Builder(null, "關閉即時歌詞", stop).build())
                // Notification.EXTRA_REQUEST_PROMOTED_ONGOING, named in SDK 36.1.
                .addExtras(Bundle().apply { putBoolean("android.requestPromotedOngoing", true) }).build()
            if (!notification.hasPromotableCharacteristics()) {
                hide()
                return
            }
            try {
                manager.notify(NOTIFICATION, notification)
                last = key
            } catch (_: SecurityException) {
                hide()
                return
            }
        }
        lines.getOrNull(index + 1)?.let { next ->
            handler.postDelayed(refresh, (next.ms - position + 20).coerceIn(300L, 8000L))
        }
    }

    fun release() {
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        player.removeListener(this)
        handler.removeCallbacks(refresh)
        hide()
    }
}
