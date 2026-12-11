package com.pocketclaw.sampler.model

import kotlinx.serialization.Serializable

/** Playback behaviour for a pad. */
enum class PlayMode { ONE_SHOT, HOLD }

/**
 * A single drum pad. [sampleFile] is a path relative to the project folder
 * (null = empty pad). [chokeGroup] 0 means "no choke"; pads sharing a non-zero
 * choke group cut each other off (e.g. open/closed hi-hat).
 */
@Serializable
data class Pad(
    val index: Int,
    var name: String = "Pad ${index + 1}",
    var sampleFile: String? = null,
    var volume: Float = 1.0f,            // 0..1
    var pan: Float = 0.0f,               // -1 (L) .. +1 (R)
    var pitchSemitones: Int = 0,         // -12..+12
    var playMode: PlayMode = PlayMode.ONE_SHOT,
    var chokeGroup: Int = 0,
    var midiNote: Int = 36 + index,      // MIDI note mapped to this pad
    var trimStart: Float = 0.0f,         // fraction 0..1 of the sample
    var trimEnd: Float = 1.0f
)

/**
 * Chromatic keyboard instrument: one sample stretched across the keyboard.
 * [rootNote] is the MIDI note at which the sample plays at its native pitch.
 */
@Serializable
data class KeyboardInstrument(
    var sampleFile: String? = null,
    var rootNote: Int = 60,              // C4 (middle C) by convention here
    var attackMs: Float = 2.0f,          // ADSR attack
    var decayMs: Float = 0.0f,
    var sustain: Float = 1.0f,           // 0..1 sustain level
    var releaseMs: Float = 40.0f,        // anti-click release tail
    var volume: Float = 1.0f,
    var timeStretch: Boolean = false     // true = change pitch, keep length (WSOLA)
)

/** Which MIDI message a MIDI-Learn binding is waiting to capture. */
@Serializable
data class MidiBinding(
    var channel: Int = -1,               // -1 = any channel
    var note: Int = -1,                  // for pads / keys
    var cc: Int = -1                     // for knob assignments
)

/** Parameters a knob (CC) can be mapped to. */
enum class KnobTarget { NONE, MASTER_VOLUME, KB_ATTACK, KB_RELEASE, KB_PITCH, PAD_PITCH }

/** A learned CC -> parameter mapping. */
@Serializable
data class KnobMapping(
    var cc: Int = -1,
    var target: KnobTarget = KnobTarget.NONE,
    var padIndex: Int = -1               // when target is per-pad
)

/** A full saved project / kit. */
@Serializable
data class Project(
    var name: String = "Untitled Kit",
    var bpm: Int = 120,
    val pads: MutableList<Pad> = MutableList(8) { Pad(it) },
    var keyboard: KeyboardInstrument = KeyboardInstrument(),
    val knobMappings: MutableList<KnobMapping> = mutableListOf(),
    var version: Int = 1
)
