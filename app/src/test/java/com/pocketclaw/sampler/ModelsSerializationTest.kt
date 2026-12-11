package com.pocketclaw.sampler

import com.pocketclaw.sampler.model.Project
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelsSerializationTest {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    @Test
    fun project_roundTrips() {
        val original = Project(name = "My Kit", bpm = 128)

        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<Project>(encoded)

        assertEquals("My Kit", decoded.name)
        assertEquals(128, decoded.bpm)
        assertEquals(8, decoded.pads.size)
    }
}
