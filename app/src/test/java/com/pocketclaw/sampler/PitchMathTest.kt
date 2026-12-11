package com.pocketclaw.sampler

import com.pocketclaw.sampler.audio.PitchMath
import org.junit.Assert.assertEquals
import org.junit.Test

class PitchMathTest {

    @Test
    fun ratioFromSemitones_octaveUp_isTwo() {
        assertEquals(2.0, PitchMath.ratioFromSemitones(12), 1e-9)
    }

    @Test
    fun ratioFromSemitones_zero_isOne() {
        assertEquals(1.0, PitchMath.ratioFromSemitones(0), 1e-9)
    }

    @Test
    fun ratioFromSemitones_octaveDown_isHalf() {
        assertEquals(0.5, PitchMath.ratioFromSemitones(-12), 1e-9)
    }

    @Test
    fun ratioFromNote_octaveAboveRoot_isTwo() {
        assertEquals(2.0, PitchMath.ratioFromNote(72, 60), 1e-9)
    }
}
