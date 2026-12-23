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
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import androidx.media3.common.Player
import java.text.BreakIterator
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

internal const val ENABLED = "liveLyrics"
internal const val CHANNEL = "sodam.lyrics"
internal const val NOTIFICATION = 604
internal fun Context.settings() = getSharedPreferences("listening", Context.MODE_PRIVATE)
internal val refreshLiveLyrics = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

internal fun shortLine(text: String): String {
    val value = text.trim()
    val chars = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(value) }
    val end = chars.next(5)
    return if (end == BreakIterator.DONE) value else value.substring(0, end).trimEnd()
}

internal data class LiveFrame(val current: String, val next: String?, val intro: Boolean) {
    val expanded get() = if (next == null) current else "$current\n下一句　$next"
}

internal fun List<Line>.liveFrame(index: Int): LiveFrame =
    LiveFrame(getOrNull(index)?.text ?: "前奏", getOrNull(index + 1)?.text, index < 0)

internal fun nextRefresh(remainingMs: Long, speed: Float) =
    (remainingMs / speed.coerceAtLeast(0.1f)).toLong().plus(15).coerceIn(220L, 30_000L)

class StopLyrics : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.settings().edit { putBoolean(ENABLED, false) }
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION)
    }
}

// MediaStyle remains owned by Media3. The user can separately follow time-sensitive lyric lines.
@RequiresApi(36)
internal class LiveLyrics(private val context: Context, private val player: Player,
                          private val open: PendingIntent, scope: CoroutineScope) : Player.Listener, SharedPreferences.OnSharedPreferenceChangeListener {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val prefs = context.settings()
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = Runnable { update() }
    private val stop = PendingIntent.getBroadcast(context, 0, Intent(context, StopLyrics::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private var last: Pair<String, LiveFrame>? = null

    init {
        prefs.registerOnSharedPreferenceChangeListener(this)
        player.addListener(this)
        scope.launch {
            refreshLiveLyrics.collect {
                // Repost if returning from Settings after a channel change.
                if (last != null && manager.activeNotifications.none { it.id == NOTIFICATION }) last = null
                update()
            }
        }
        scope.launch { Catalog.details.collect { update() } }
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
            !Share.isId(item.mediaId) || manager.liveAccess() != LiveAccess.READY ||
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
        val frame = lines.liveFrame(index)
        val key = item.mediaId to frame
        if (key != last) {
            if (last == null) {
                manager.createNotificationChannel(NotificationChannel(CHANNEL, "即時歌詞",
                    NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null) })
            }
            val title = item.mediaMetadata.title?.toString().orEmpty().ifBlank { "SodaM" }
            val notification = Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_note)
                .setContentTitle(title).setSubText(item.mediaMetadata.artist)
                .setContentText(frame.current)
                .setStyle(Notification.BigTextStyle().bigText(frame.expanded))
                .setShortCriticalText(shortLine(if (frame.intro) title else frame.current))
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
            handler.postDelayed(refresh, nextRefresh(next.ms - position, player.playbackParameters.speed))
        }
    }

    fun release() {
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        player.removeListener(this)
        handler.removeCallbacks(refresh)
        hide()
    }
}
