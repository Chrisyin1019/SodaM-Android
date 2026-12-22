package dev.sodam.android

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Process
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
    if (seconds > 0) info.setDurationMs(seconds * 1000)
    return MediaItem.Builder().setMediaId(id).setMediaMetadata(info.build())
        .setUri(localUri ?: ("sodam://track/" + id).toUri()).build()
}

fun MediaItem.asTrack() = with(mediaMetadata) {
    Track(mediaId, title.toString(), artist?.toString().orEmpty(), artworkUri?.toString().orEmpty(),
        (durationMs ?: 0L) / 1000)
}

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private lateinit var session: MediaSession

    override fun onCreate() {
        super.onCreate()
        val http = DefaultHttpDataSource.Factory().setConnectTimeoutMs(12_000).setReadTimeoutMs(18_000)
        val source = ResolvingDataSource.Factory(DefaultDataSource.Factory(this, http)) { request ->
            val uri = request.uri
            when {
                uri.scheme == "content" -> request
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
            override fun onPlayerError(error: PlaybackException) {
                player.currentMediaItem?.mediaId?.let(Catalog::invalidate)
            }
        })
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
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
        session.player.release()
        session.release()
        super.onDestroy()
    }
}
