package dev.sodam.android

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.UUID

data class Playing(
    val track: Track? = null, val index: Int = 0, val queue: List<Track> = emptyList(),
    val active: Boolean = false, val loading: Boolean = false, val durationMs: Long = 0,
    val error: String? = null, val repeat: Int = Player.REPEAT_MODE_OFF
) {
    val hasNext get() = queue.isNotEmpty() && (index < queue.lastIndex || repeat == Player.REPEAT_MODE_ALL)
}

class MusicModel(private val app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("listening", 0)
    var recent by mutableStateOf(runCatching {
        val array = JSONArray(prefs.getString("recent", "[]"))
        List(array.length()) { Track.from(array.getJSONObject(it)) }
    }.getOrDefault(emptyList()))
        private set
    var query by mutableStateOf("")
        private set
    var submitted by mutableStateOf("")
        private set
    var searching by mutableStateOf(false)
        private set
    var notice by mutableStateOf<String?>(null)
        private set
    var results by mutableStateOf<List<Track>>(emptyList())
        private set
    var expanded by mutableStateOf(false)
    var playing by mutableStateOf(Playing())
        private set
    var progress by mutableLongStateOf(0L)
        private set
    var connected by mutableStateOf(false)
        private set
    var serviceError by mutableStateOf(false)
        private set
    private var recordedId: String? = null
    private var searchJob: Job? = null
    private var controller: MediaController? = null
    private var connection: ListenableFuture<MediaController>? = null
    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refresh(player)
        }
    }

    fun connect() {
        if (connection != null && !serviceError) return
        connection?.let(MediaController::releaseFuture)
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        serviceError = false
        val future = MediaController.Builder(app, token).setListener(object : MediaController.Listener {
            override fun onDisconnected(controller: MediaController) {
                if (this@MusicModel.controller !== controller) return
                this@MusicModel.controller = null
                serviceError = true
                connected = false
            }
        }).buildAsync()
        connection = future
        future.addListener({
            if (connection === future) {
                try {
                    val control = future.get()
                    controller = control
                    control.addListener(listener)
                    connected = true
                    refresh(control)
                } catch (_: Exception) {
                    serviceError = true
                }
            }
        }, androidx.core.content.ContextCompat.getMainExecutor(app))
    }

    fun tick() {
        controller?.let { progress = it.currentPosition.coerceAtLeast(0) }
    }

    private fun refresh(player: Player) {
        val queue = List(player.mediaItemCount) { player.getMediaItemAt(it).asTrack() }
        val track = player.currentMediaItem?.asTrack()
        val error = if (player.playerError != null && track != null) {
            when {
                track.local -> "無法播放此檔案，請選擇含有音軌的音訊或影片。"
                else -> Catalog.errorFor(track.id) ?: "播放中斷，請檢查網路後再試。"
            }
        } else null
        playing = Playing(
            track, player.currentMediaItemIndex, queue,
            player.playWhenReady && player.playbackState != Player.STATE_ENDED && error == null,
            player.playbackState == Player.STATE_BUFFERING,
            player.duration.takeIf { it > 0 } ?: ((track?.seconds ?: 0L) * 1000),
            error, player.repeatMode
        )
        tick()
        if (track?.id != recordedId) recordedId = null
        if (player.isPlaying && track != null && !track.local && recordedId == null) {
            recordedId = track.id
            recent = listOf(track) + recent.filterNot { it.id == track.id }.take(29)
            prefs.edit().putString("recent", JSONArray(recent.map { it.json() }).toString()).apply()
        }
    }

    fun clearHistory() {
        recent = emptyList()
        prefs.edit().remove("recent").apply()
    }

    fun edit(value: String) {
        query = value.take(2048)
        if (value.trim() != submitted || notice != null) {
            searchJob?.cancel()
            searching = false
            results = emptyList()
            submitted = ""
            notice = null
        }
    }

    fun search(value: String = query) {
        val keyword = value.trim()
        if (keyword.isEmpty()) return
        searchJob?.cancel()
        query = keyword
        submitted = keyword
        notice = null
        results = emptyList()
        searching = true
        searchJob = viewModelScope.launch {
            try {
                results = Catalog.find(keyword)
                if (results.isEmpty()) notice = "沒有取得歌曲，換個歌名或歌手再試。"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notice = (e as? MusicError)?.message ?: "暫時無法連線，請檢查網路後再試。"
            }
            searching = false
        }
    }

    fun choose(tracks: List<Track>, index: Int) {
        val player = controller ?: return
        if (index !in tracks.indices) return
        if (playing.track?.id == tracks[index].id && playing.queue == tracks) {
            if (!playing.active) toggle()
        } else {
            player.setMediaItems(tracks.map { it.asMediaItem() }, index, 0L)
            player.prepare()
            player.play()
        }
        expanded = true
    }

    fun openFile(uri: Uri) {
        if (uri.scheme != "content") return
        viewModelScope.launch {
            val name = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null }
                }.getOrNull()
            }
            val local = Track("local:" + UUID.randomUUID(), name ?: "本機音訊", "本機檔案")
            val player = controller ?: return@launch
            player.setMediaItem(local.asMediaItem(uri))
            player.prepare()
            player.play()
            expanded = true
        }
    }

    fun toggle() {
        val player = controller ?: return
        if (playing.active) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    fun seek(ms: Long) {
        val value = ms.coerceIn(0L, playing.durationMs)
        controller?.seekTo(value)
        progress = value
    }

    fun jump(index: Int) {
        val player = controller ?: return
        if (index !in playing.queue.indices) return
        player.seekToDefaultPosition(index)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }

    fun next() {
        if (playing.hasNext) jump((playing.index + 1) % playing.queue.size)
    }

    fun repeat() {
        controller?.repeatMode = when (playing.repeat) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    override fun onCleared() {
        controller?.removeListener(listener)
        controller = null
        val previous = connection
        connection = null
        previous?.let(MediaController::releaseFuture)
        super.onCleared()
    }
}
