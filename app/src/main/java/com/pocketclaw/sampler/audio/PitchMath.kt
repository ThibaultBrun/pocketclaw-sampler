package com.pocketclaw.sampler.audio

/**
 * Pure pitch math helpers (standalone, no Android/native deps) so the core
 * frequency-ratio logic can be unit-tested on the JVM.
 */
object PitchMath {
    /** Playback ratio for a pitch shift of [s] semitones. */
    fun ratioFromSemitones(s: Int): Double = Math.pow(2.0, s / 12.0)

    /** Playback ratio to render [note] when the sample's native pitch is [root]. */
    fun ratioFromNote(note: Int, root: Int): Double = Math.pow(2.0, (note - root) / 12.0)
}
