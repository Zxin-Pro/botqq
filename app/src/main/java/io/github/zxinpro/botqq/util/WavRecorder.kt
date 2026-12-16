package io.github.zxinpro.botqq.util

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** 用 AudioRecord 录 16kHz 单声道 PCM 并写成 WAV 文件。 */
class WavRecorder {
    private var rec: AudioRecord? = null
    private var thread: Thread? = null
    @Volatile private var running = false

    fun start(outFile: File): Boolean {
        return try {
            val rate = 16000
            val min = AudioRecord.getMinBufferSize(
                rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            if (min <= 0) return false
            val r = AudioRecord(
                MediaRecorder.AudioSource.MIC, rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, min * 2
            )
            if (r.state != AudioRecord.STATE_INITIALIZED) return false
            rec = r
            running = true
            thread = Thread {
                val fos = FileOutputStream(outFile)
                fos.write(ByteArray(44))
                var payload = 0
                val buf = ByteArray(min)
                r.startRecording()
                while (running) {
                    val n = r.read(buf, 0, buf.size)
                    if (n > 0) {
                        fos.write(buf, 0, n)
                        payload += n
                    }
                }
                runCatching { r.stop() }
                runCatching { r.release() }
                fos.close()
                java.io.RandomAccessFile(outFile, "rw").use { raf ->
                    raf.seek(0)
                    raf.write(wavHeader(rate, payload))
                }
            }.also { it.start() }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun stop() {
        running = false
        runCatching { thread?.join(2000) }
    }

    private fun wavHeader(rate: Int, dataLen: Int): ByteArray {
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray())
        h.putInt(dataLen + 36)
        h.put("WAVE".toByteArray())
        h.put("fmt ".toByteArray())
        h.putInt(16)
        h.putShort(1)
        h.putShort(1)
        h.putInt(rate)
        h.putInt(rate * 2)
        h.putShort(2)
        h.putShort(16)
        h.put("data".toByteArray())
        h.putInt(dataLen)
        return h.array()
    }
}
