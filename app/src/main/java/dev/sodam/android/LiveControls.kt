package dev.sodam.android

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

internal enum class LiveAccess { NOTIFICATIONS, CHANNEL, PROMOTION, READY }

@RequiresApi(36)
internal fun NotificationManager.liveAccess(): LiveAccess {
    if (!areNotificationsEnabled()) return LiveAccess.NOTIFICATIONS
    val channel = getNotificationChannel(CHANNEL)
    if (channel != null && channel.importance < NotificationManager.IMPORTANCE_LOW) return LiveAccess.CHANNEL
    return if (canPostPromotedNotifications()) LiveAccess.READY else LiveAccess.PROMOTION
}

@RequiresApi(36)
private fun Context.openLiveSettings(access: LiveAccess) {
    val app = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    val specific = when (access) {
        LiveAccess.CHANNEL -> Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL)
        LiveAccess.PROMOTION -> Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
        else -> null
    }?.putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())
    if (listOfNotNull(specific, app, details).none { runCatching { startActivity(it) }.isSuccess }) {
        Toast.makeText(this, "請從系統設定開啟 SodaM 的通知與即時更新。", Toast.LENGTH_LONG).show()
    }
}

@Composable
internal fun LiveSwitch(icon: Boolean, playing: Boolean, detail: Details?) {
    if (Build.VERSION.SDK_INT < 36) return
    val context = LocalContext.current
    val prefs = remember(context) { context.settings() }
    var enabled by remember { mutableStateOf(prefs.getBoolean(ENABLED, false)) }
    var show by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == ENABLED) enabled = prefs.getBoolean(ENABLED, false)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    if (icon) {
        Action(Sign.Bars, if (enabled) "即時歌詞已開啟" else "即時歌詞",
            tint = if (enabled) colors.primary else colors.onSurfaceVariant) { show = true }
    } else {
        TextButton(onClick = { show = true }) { Text(if (enabled) "即時歌詞已開" else "即時歌詞", maxLines = 1) }
    }
    if (!show) return

    val manager = context.getSystemService(NotificationManager::class.java)
    // Only inspect our own notification while this panel is visible.
    val report by remember(manager, enabled) {
        flow {
            while (true) {
                val access = manager.liveAccess()
                val flags = if (enabled && access == LiveAccess.READY)
                    manager.activeNotifications.firstOrNull { it.id == NOTIFICATION }?.notification?.flags else null
                emit(access to flags)
                delay(1200)
            }
        }
    }.collectAsStateWithLifecycle(remember(manager) { manager.liveAccess() to null }, minActiveState = Lifecycle.State.RESUMED)
    val (access, flags) = report
    val message = when {
        !enabled -> "播放有同步歌詞的汽水歌曲時，狀態列會顯示短句。展開通知可看這一句和下一句，暫停時自動收起。"
        access == LiveAccess.NOTIFICATIONS -> "請允許 SodaM 傳送通知。回到播放器後會自動套用。"
        access == LiveAccess.CHANNEL -> "請開啟「即時歌詞」通知類別，並允許它顯示在狀態列。"
        access == LiveAccess.PROMOTION -> "請允許 SodaM 顯示「即時更新」。回來後會自動套用。"
        detail?.lines?.isEmpty() == true -> "這首歌沒有同步歌詞。切到有歌詞的歌曲時會自動顯示。"
        !playing -> "播放時顯示即時歌詞，暫停時自動收起。"
        flags == null -> "已開啟，等待系統顯示歌詞通知。"
        flags and Notification.FLAG_PROMOTED_ONGOING != 0 -> "系統已將歌詞設為即時更新。展開通知可看這一句和下一句。"
        else -> "歌詞已顯示在通知中心。系統目前未將它設為即時更新。"
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) refreshLiveLyrics.tryEmit(Unit)
    }
    AlertDialog(onDismissRequest = { show = false }, title = { Text("即時歌詞") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(message)
                if (enabled && access != LiveAccess.READY) {
                    TextButton(onClick = { context.openLiveSettings(access) }) { Text("前往設定") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (enabled) {
                    prefs.edit { putBoolean(ENABLED, false) }
                    show = false
                } else {
                    prefs.edit { putBoolean(ENABLED, true) }
                    if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }) { Text(if (enabled) "關閉即時歌詞" else "開啟即時歌詞") }
        },
        dismissButton = { TextButton(onClick = { show = false }) { Text(if (enabled) "完成" else "取消") } })
}
