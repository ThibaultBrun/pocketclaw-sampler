package com.pocketclaw.sampler.audio

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Records the device microphone to a 44.1kHz / 16-bit mono WAV file using
 * [AudioRecord] with the VOICE/UNPROCESSED source for the cleanest sampling.
 */
class MicRecorder {

    @Volatile private var recording = false
    private var thread: Thread? = null

    val isRecording: Boolean get() = recording

    fun start(outFile: File, onLevel: ((Float) -> Unit)? = null) {
        if (recording) return
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val source = runCatching { MediaRecorder.AudioSource.UNPROCESSED }
            .getOrDefault(MediaRecorder.AudioSource.MIC)

        val recorder = AudioRecord(
            source, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, minBuf * 2
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release(); return
        }

        recording = true
        thread = Thread {
            val raf = RandomAccessFile(outFile, "rw")
            writePlaceholderHeader(raf)
            var total = 0
            val buf = ByteArray(minBuf)
            recorder.startRecording()
            try {
                while (recording) {
                    val n = recorder.read(buf, 0, buf.size)
                    if (n > 0) {
                        raf.write(buf, 0, n)
                        total += n
                        onLevel?.invoke(peak(buf, n))
                    }
                }
            } finally {
                recorder.stop(); recorder.release()
                finalizeHeader(raf, total)
                raf.close()
            }
        }.also { it.start() }
    }

    suspend fun stop() = withContext(Dispatchers.IO) {
        recording = false
        thread?.join()
        thread = null
    }

    private fun peak(buf: ByteArray, n: Int): Float {
        var max = 0
        var i = 0
        while (i + 1 < n) {
            val s = (buf[i].toInt() and 0xFF) or (buf[i + 1].toInt() shl 8)
            val v = kotlin.math.abs(s)
            if (v > max) max = v
            i += 2
        }
        return max / 32768f
    }

    private fun writePlaceholderHeader(raf: RandomAccessFile) {
        raf.seek(0); raf.write(ByteArray(44))
    }

    private fun finalizeHeader(raf: RandomAccessFile, dataBytes: Int) {
        val channels = 1; val bits = 16
        val byteRate = SAMPLE_RATE * channels * bits / 8
        fun le32(v: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
        fun le16(v: Int) = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array()
        raf.seek(0)
        raf.write("RIFF".toByteArray()); raf.write(le32(36 + dataBytes))
        raf.write("WAVE".toByteArray())
        raf.write("fmt ".toByteArray()); raf.write(le32(16)); raf.write(le16(1))
        raf.write(le16(channels)); raf.write(le32(SAMPLE_RATE)); raf.write(le32(byteRate))
        raf.write(le16(channels * bits / 8)); raf.write(le16(bits))
        raf.write("data".toByteArray()); raf.write(le32(dataBytes))
    }

    companion object { const val SAMPLE_RATE = 44100 }
}
