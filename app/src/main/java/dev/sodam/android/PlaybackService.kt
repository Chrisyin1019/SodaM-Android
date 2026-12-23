package dev.sodam.android

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Process
import kotlinx.coroutines.*
import androidx.core.net.toUri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import java.io.IOException

fun Track.asMediaItem(localUri: Uri? = null): MediaItem {
    val info = MediaMetadata.Builder().setTitle(title).setArtist(artist)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
    if (cover.startsWith("https://")) info.setArtworkUri(cover.toUri())
    if (station != null || music.isNotBlank()) info.setExtras(Bundle().apply {
        putString("station", station?.name)
        putString("credit", music)
    })
    if (seconds > 0) info.setDurationMs(seconds * 1000)
    return MediaItem.Builder().setMediaId(id).setMediaMetadata(info.build())
        .setUri(localUri ?: if (douyin) ("sodam://douyin/" + id.removePrefix("dy:")).toUri()
            else ("sodam://track/" + id).toUri()).build()
}

fun MediaItem.asTrack() = with(mediaMetadata) {
    Track(mediaId, title.toString(), artist?.toString().orEmpty(), artworkUri?.toString().orEmpty(),
        (durationMs ?: 0L) / 1000, Station.entries.find { it.name == extras?.getString("station") },
        extras?.getString("credit").orEmpty())
}

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private lateinit var session: MediaSession
    private var live: LiveLyrics? = null
    private val jobs = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var refill: Job? = null
    private var round = 0
    private var skipped = 0

    // The service owns continuation, including when the screen is locked and the activity is gone.
    private fun continueRadio(player: Player) {
        val current = player.currentMediaItem ?: return
        if (current.asTrack().station == null || player.repeatMode != Player.REPEAT_MODE_OFF) return
        if (player.mediaItemCount - player.currentMediaItemIndex > 4 || refill?.isActive == true) return
        val first = player.getMediaItemAt(0)
        val queue = List(player.mediaItemCount) { player.getMediaItemAt(it).asTrack() }
        refill = jobs.launch {
            val additions = Radio.batch(++round, queue)
            if (additions.isEmpty() || player.repeatMode != Player.REPEAT_MODE_OFF || player.mediaItemCount != queue.size ||
                player.getMediaItemAt(0) !== first || player.currentMediaItem?.asTrack()?.station == null) return@launch
            val ended = player.playbackState == Player.STATE_ENDED && player.playWhenReady
            player.addMediaItems(additions.map { it.asMediaItem() })
            if (ended) {
                player.seekToDefaultPosition(queue.size)
                player.prepare()
            }
            if (player.currentMediaItemIndex > 36) player.removeMediaItems(0, player.currentMediaItemIndex - 24)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val http = DefaultHttpDataSource.Factory().setConnectTimeoutMs(12_000).setReadTimeoutMs(18_000)
        val source = ResolvingDataSource.Factory(DefaultDataSource.Factory(this, http)) { request ->
            val uri = request.uri
            when {
                uri.scheme == "content" -> request
                uri.scheme == "sodam" && uri.host == "douyin" && Share.isId(uri.lastPathSegment.orEmpty()) ->
                    request.withUri(Catalog.resolve("dy:" + uri.lastPathSegment!!).toUri())
                        .withAdditionalHeaders(Douyin.headers())
                uri.scheme == "sodam" && uri.host == "track" && Share.isId(uri.lastPathSegment.orEmpty()) ->
                    request.withUri(Catalog.resolve(uri.lastPathSegment!!).toUri())
                else -> throw IOException("不支援這個音源。")
            }
        }
        val factory = DefaultMediaSourceFactory(source)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(1))
        val player = ExoPlayer.Builder(this).setMediaSourceFactory(factory)
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK).build()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                    refill?.cancel()
                    round = 0
                    skipped = 0
                }
                continueRadio(player)
            }
            override fun onRepeatModeChanged(repeatMode: Int) = continueRadio(player)
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) skipped = 0
            }
            override fun onPlayerError(error: PlaybackException) {
                val failed = player.currentMediaItem ?: return
                Catalog.invalidate(failed.mediaId)
                if (failed.asTrack().station == null || !player.playWhenReady || skipped >= 2 ||
                    player.repeatMode != Player.REPEAT_MODE_OFF) return
                jobs.launch {
                    delay(450)
                    if (player.currentMediaItem !== failed || player.playerError == null ||
                        !player.playWhenReady || !player.hasNextMediaItem()) return@launch
                    skipped++
                    player.seekToNextMediaItem()
                    player.prepare()
                }
            }
        })
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java).setAction(MainActivity.SHOW_PLAYER),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (android.os.Build.VERSION.SDK_INT >= 36) live = LiveLyrics(this, player, open, jobs)
        session = MediaSession.Builder(this, player).setSessionActivity(open)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
                    if (controller.uid == Process.myUid()) return super.onConnect(session, controller)
                    if (!controller.isTrusted) return MediaSession.ConnectionResult.reject()
                    // Headsets and system controls may navigate, but never inject media URIs.
                    val commands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                        .remove(Player.COMMAND_SET_MEDIA_ITEM)
                        .remove(Player.COMMAND_CHANGE_MEDIA_ITEMS).build()
                    return MediaSession.ConnectionResult.accept(MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS, commands)
                }
            }).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        if (android.os.Build.VERSION.SDK_INT >= 36) live?.release()
        jobs.cancel()
        session.player.release()
        session.release()
        super.onDestroy()
    }
}
