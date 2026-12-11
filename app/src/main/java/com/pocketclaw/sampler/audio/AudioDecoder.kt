package com.pocketclaw.sampler.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Decoded PCM result handed to the native engine. */
data class DecodedAudio(val floats: FloatArray, val channels: Int, val sampleRate: Int)

/**
 * Decodes any Android-supported audio file (mp3, aac/m4a, wav, ogg…) to
 * interleaved float frames via MediaExtractor + MediaCodec. WAV also has a
 * fast native path; this covers the compressed formats.
 */
object AudioDecoder {

    fun decode(context: Context, uri: Uri): DecodedAudio? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            decodeInternal(extractor)
        } catch (e: Exception) {
            null
        } finally {
            extractor.release()
        }
    }

    private fun decodeInternal(extractor: MediaExtractor): DecodedAudio? {
        var trackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                trackIndex = i; format = f; break
            }
        }
        if (trackIndex < 0 || format == null) return null
        extractor.selectTrack(trackIndex)

        val mime = format.getString(MediaFormat.KEY_MIME)!!
        val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(format, null, null, 0)
        codec.start()

        val out = ArrayList<Float>(sampleRate * channels)
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false

        while (!outputDone) {
            if (!inputDone) {
                val inIndex = codec.dequeueInputBuffer(10_000)
                if (inIndex >= 0) {
                    val buf = codec.getInputBuffer(inIndex)!!
                    val size = extractor.readSampleData(buf, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(inIndex, 0, 0, 0,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val outIndex = codec.dequeueOutputBuffer(info, 10_000)
            if (outIndex >= 0) {
                val buf = codec.getOutputBuffer(outIndex)!!
                buf.order(ByteOrder.LITTLE_ENDIAN)
                // PCM 16-bit expected from most decoders
                val shorts = buf.asShortBuffer()
                while (shorts.hasRemaining()) out.add(shorts.get() / 32768f)
                codec.releaseOutputBuffer(outIndex, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
            }
        }
        codec.stop(); codec.release()

        return DecodedAudio(out.toFloatArray(), channels, sampleRate)
    }
}
