package dev.sodam.android

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.*
import okhttp3.Call
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

internal fun Track.mp3Name(): String {
    val name = if (local) title.substringBeforeLast('.') else "$title - $artist"
    return name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]+"""), " ").trim(' ', '.')
        .take(64).trimEnd().ifBlank { "SodaM" } + ".mp3"
}

// Retain the source while the system file picker is open, even on a track change.
internal class Mp3Export(private val app: Context, private val scope: CoroutineScope) {
    private data class Source(val id: String, val local: Uri?)
    private var pending: Source? = null
    private var job: Job? = null
    @Volatile private var call: Call? = null
    var percent by mutableStateOf<Int?>(null)
        private set

    fun prepare(track: Track, local: Uri?, details: Details?): Boolean {
        when {
            percent != null || pending != null -> return false
            track.local && local == null -> toast("請重新開啟這份本機檔案。")
            track.local || (details?.offline == true && !details.preview) -> {
                pending = Source(track.id, local)
                return true
            }
            details == null -> toast("尚未取得音源，請稍後再試。")
            details.preview -> toast("試聽片段無法下載。")
            else -> toast("這個音源未開放訪客下載，可改用有下載權限的原聲或本機音訊。")
        }
        return false
    }

    fun cancel() {
        job?.cancel()
        call?.cancel()
    }

    fun save(destination: Uri?) {
        val source = pending ?: return
        pending = null
        if (destination?.scheme != "content") return
        percent = 0
        job = scope.launch {
            var saved = false
            try {
                withContext(Dispatchers.IO) {
                    val temp = if (source.local == null) File.createTempFile("audio-", ".tmp", app.cacheDir) else null
                    try {
                        if (temp != null) download(source.id, temp)
                        ensureActive()
                        val output = app.contentResolver.openOutputStream(destination, "w")
                            ?: throw MusicError("無法寫入選擇的位置。")
                        output.buffered().use { out ->
                            val start = if (temp == null) 0 else 50
                            Mp3Encoder.convert(app, source.local, temp, out) { fraction ->
                                percent = start + (fraction * (100 - start)).toInt()
                            }
                        }
                        saved = true
                    } finally {
                        temp?.delete()
                    }
                }
                toast("已儲存 MP3")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isActive) toast((e as? MusicError)?.message ?: "儲存失敗，請確認網路、音訊格式與剩餘空間。")
            } finally {
                // ACTION_CREATE_DOCUMENT always gives us a newly created document.
                if (!saved) withContext(NonCancellable + Dispatchers.IO) {
                    runCatching { DocumentsContract.deleteDocument(app.contentResolver, destination) }
                }
                call = null
                percent = null
            }
        }
    }

    private suspend fun download(id: String, file: File) {
        val request = Request.Builder().url(Catalog.offlineUrl(id))
        if (id.startsWith("dy:")) Douyin.headers().forEach { (key, value) -> request.header(key, value) }
        val transfer = Catalog.links.newBuilder().readTimeout(25, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.MINUTES).build().newCall(request.build())
        call = transfer
        val context = currentCoroutineContext()
        context.ensureActive()
        transfer.execute().use { response ->
            val body = response.body ?: throw MusicError("找不到音訊。")
            if (response.code != 200) throw MusicError("暫時無法下載音訊，請重新播放後再試。")
            val length = body.contentLength()
            val limit = 256L * 1024 * 1024
            if (length > limit) throw MusicError("音源超過 256 MB。")
            val storage = app.getSystemService(android.os.storage.StorageManager::class.java)
            if (length > 0 && storage != null) {
                val space = runCatching { storage.getAllocatableBytes(storage.getUuidForPath(file)) }.getOrNull()
                if (space != null && length > space) throw MusicError("裝置空間不足。")
            }
            val input = body.byteStream()
            val buffer = ByteArray(65536)
            var size = 0L
            file.outputStream().use { out ->
                while (true) {
                    context.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    size += count
                    if (size > limit) throw MusicError("音源超過 256 MB。")
                    out.write(buffer, 0, count)
                    if (length > 0) percent = (50L * size / length).toInt()
                }
            }
            if (size == 0L || length >= 0L && length != size) throw MusicError("下載不完整，請再試一次。")
        }
    }

    private fun toast(message: String) = Toast.makeText(app, message, Toast.LENGTH_LONG).show()
}
