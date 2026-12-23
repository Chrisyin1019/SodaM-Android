package dev.sodam.android

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.OutputStream
import java.nio.ByteBuffer

/** Decode only the first audio track, then feed 16-bit PCM to LAME in bounded chunks. */
internal object Mp3Encoder {
    init { System.loadLibrary("sodamp3") }

    private external fun create(sampleRate: Int, channels: Int): Long
    private external fun encode(handle: Long, pcm: ByteBuffer?, bytes: Int, output: ByteArray): Int
    private external fun destroy(handle: Long)

    suspend fun convert(app: Context, local: Uri?, file: File?, out: OutputStream, progress: (Float) -> Unit) {
        val extractor = MediaExtractor()
        try {
            if (local != null) extractor.setDataSource(app, local, null)
            else extractor.setDataSource(checkNotNull(file).absolutePath)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw MusicError("這份檔案沒有音軌。")
            val format = extractor.getTrackFormat(track)
            val mime = checkNotNull(format.getString(MediaFormat.KEY_MIME))
            extractor.selectTrack(track)
            if (extractor.drmInitData != null) throw MusicError("受保護的音訊無法另存。")
            val codec = MediaCodec.createDecoderByType(mime)
            try {
                format.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                codec.configure(format, null, null, 0)
                codec.start()
                val length = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
                process(codec, extractor, length, out, progress)
            } finally {
                codec.release()
            }
        } finally {
            extractor.release()
        }
    }

    private suspend fun process(codec: MediaCodec, extractor: MediaExtractor, duration: Long,
                                out: OutputStream, progress: (Float) -> Unit) {
        var handle = 0L
        val bytes = ByteArray(32768)
        val info = MediaCodec.BufferInfo()
        var eof = false
        var stalled = 0
        var previous = -1
        fun write(pcm: ByteBuffer?, count: Int) {
            val written = encode(handle, pcm, count, bytes)
            if (written < 0) throw MusicError("無法將此音軌編碼成 MP3。")
            out.write(bytes, 0, written)
        }
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                if (!eof) {
                    val input = codec.dequeueInputBuffer(4000)
                    if (input >= 0) {
                        val data = checkNotNull(codec.getInputBuffer(input))
                        if (extractor.sampleTrackIndex >= 0 && extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED != 0) {
                            throw MusicError("受保護的音訊無法另存。")
                        }
                        val n = extractor.readSampleData(data, 0)
                        if (n < 0) {
                            eof = true
                            codec.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        } else {
                            codec.queueInputBuffer(input, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                            stalled = 0
                        }
                    }
                }
                val slot = codec.dequeueOutputBuffer(info, 5000)
                if (slot < 0) {
                    check(++stalled < 2000)
                    continue
                }
                stalled = 0
                try {
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        if (handle == 0L) {
                            val format = codec.outputFormat
                            if (format.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                                format.getInteger(MediaFormat.KEY_PCM_ENCODING) != AudioFormat.ENCODING_PCM_16BIT) {
                                throw MusicError("此裝置無法轉換這種音訊格式。")
                            }
                            handle = create(format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
                            if (handle == 0L) throw MusicError("目前支援單聲道與雙聲道音訊。")
                        }
                        val pcm = checkNotNull(codec.getOutputBuffer(slot))
                        pcm.position(info.offset)
                        pcm.limit(info.offset + info.size)
                        while (pcm.hasRemaining()) {
                            val count = minOf(32768, pcm.remaining())
                            write(pcm.slice(), count)
                            pcm.position(pcm.position() + count)
                        }
                        if (duration > 0) {
                            val percent = (info.presentationTimeUs * 100 / duration).toInt().coerceIn(0, 99)
                            if (percent != previous) progress(percent / 100f)
                            previous = percent
                        }
                    }
                } finally {
                    codec.releaseOutputBuffer(slot, false)
                }
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
            if (handle == 0L) throw MusicError("音軌沒有可轉換的內容。")
            write(null, 0)
        } finally {
            if (handle != 0L) destroy(handle)
        }
    }
}
