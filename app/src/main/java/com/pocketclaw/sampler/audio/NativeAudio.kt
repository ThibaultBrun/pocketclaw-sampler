package com.pocketclaw.sampler.audio

/**
 * JNI bridge to the native Oboe engine (libpocketclaw.so).
 *
 * All methods are thin wrappers over C++. The engine runs its own realtime
 * audio thread; these calls just post commands / load samples.
 */
object NativeAudio {

    /** Reserved sample id for the chromatic keyboard instrument. */
    const val KEYBOARD_ID = -1

    init {
        System.loadLibrary("pocketclaw")
    }

    external fun nativeStart(): Boolean
    external fun nativeStop()
    external fun nativeSampleRate(): Int

    external fun nativeLoadSample(id: Int, path: String): Boolean
    external fun nativeLoadFloatSample(id: Int, data: FloatArray, channels: Int, rate: Int): Boolean

    external fun nativeTriggerPad(
        padIndex: Int, chokeGroup: Int, oneShot: Boolean,
        volume: Float, pan: Float, pitch: Int, trimStart: Float, trimEnd: Float
    )

    external fun nativeTriggerKey(
        note: Int, root: Int, volume: Float,
        attackMs: Float, decayMs: Float, sustain: Float, releaseMs: Float
    )

    external fun nativeNoteOff(noteId: Int)
    external fun nativeAllNotesOff()

    // time-stretch keyboard (pitch without changing length)
    external fun nativeTriggerKeyStretched(
        note: Int, root: Int, volume: Float,
        attackMs: Float, decayMs: Float, sustain: Float, releaseMs: Float
    )
    external fun nativeClearStretchCache()

    // master capture / mixdown
    external fun nativeStartCapture()
    external fun nativeStopCaptureToWav(path: String): Int

    // waveform peaks for the trim editor
    external fun nativeWaveformPeaks(path: String, buckets: Int): FloatArray

    // auto-trim leading/trailing silence from a recorded WAV (in place)
    external fun nativeAutoTrimWav(path: String, threshold: Float): Int

    // normalise loudness so all samples sit at the same level (RMS target)
    external fun nativeNormalizeWav(path: String, targetRms: Float): Boolean

    // --- convenience ---

    fun start(): Boolean = nativeStart()
    fun stop() = nativeStop()
    fun sampleRate(): Int = nativeSampleRate()
}
