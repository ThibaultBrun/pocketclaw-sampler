package com.pocketclaw.sampler

import com.pocketclaw.sampler.model.KeyboardInstrument
import com.pocketclaw.sampler.model.Pad
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelsDefaultsTest {

    @Test
    fun pad_defaults() {
        val pad = Pad(0)
        assertEquals(36, pad.midiNote)
        assertEquals(0f, pad.trimStart, 0f)
        assertEquals(1f, pad.trimEnd, 0f)
    }

    @Test
    fun keyboardInstrument_defaultRootNote() {
        assertEquals(60, KeyboardInstrument().rootNote)
    }
}
