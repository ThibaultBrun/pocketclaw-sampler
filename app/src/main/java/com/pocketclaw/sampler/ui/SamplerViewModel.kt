package com.pocketclaw.sampler.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketclaw.sampler.audio.MicRecorder
import com.pocketclaw.sampler.audio.NativeAudio
import com.pocketclaw.sampler.audio.Sequencer
import com.pocketclaw.sampler.data.ProjectStore
import com.pocketclaw.sampler.midi.MidiEvent
import com.pocketclaw.sampler.midi.MidiManager
import com.pocketclaw.sampler.model.PlayMode
import com.pocketclaw.sampler.model.Project
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** What the MIDI-Learn system is currently waiting to bind. */
sealed class LearnTarget {
    data class Pad(val index: Int) : LearnTarget()
    object Keyboard : LearnTarget()
}

data class UiState(
    val project: Project = Project(),
    val midiDevice: String? = null,
    val engineReady: Boolean = false,
    val recordingPadIndex: Int? = null,
    val micLevel: Float = 0f,
    val learning: LearnTarget? = null,
    val playing: Boolean = false,
    val seqRecording: Boolean = false,
    val currentBeat: Int = 0
)

class SamplerViewModel(app: Application) : AndroidViewModel(app) {

    private val store = ProjectStore(app)
    private val midi = MidiManager(app)
    private val recorder = MicRecorder()
    private val sequencer = Sequencer(viewModelScope)

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private val project get() = _ui.value.project

    init {
        _ui.value = _ui.value.copy(engineReady = NativeAudio.start())
        midi.onDeviceName = { name -> _ui.value = _ui.value.copy(midiDevice = name) }
        midi.onEvent = ::handleMidi
        midi.open()

        sequencer.onBeat = { b -> _ui.value = _ui.value.copy(currentBeat = b) }
    }

    // ---------- MIDI routing + learn ----------

    private fun handleMidi(ev: MidiEvent) {
        val learn = _ui.value.learning
        if (learn != null && ev is MidiEvent.NoteOn) {
            applyLearn(learn, ev.channel, ev.note)
            _ui.value = _ui.value.copy(learning = null)
            return
        }
        when (ev) {
            is MidiEvent.NoteOn -> routeNoteOn(ev.channel, ev.note, ev.velocity)
            is MidiEvent.NoteOff -> routeNoteOff(ev.channel, ev.note)
            is MidiEvent.ControlChange -> { /* reserved for knob mapping */ }
        }
    }

    private fun applyLearn(target: LearnTarget, channel: Int, note: Int) {
        when (target) {
            is LearnTarget.Pad -> {
                project.pads[target.index].midiNote = note
                store.save(project)
            }
            LearnTarget.Keyboard -> { /* keyboard listens to all notes on ch1 */ }
        }
        _ui.value = _ui.value.copy(project = project.copy())
    }

    private fun routeNoteOn(channel: Int, note: Int, velocity: Int) {
        // pads first (match any pad bound to this note)
        val pad = project.pads.firstOrNull { it.midiNote == note }
        if (pad != null) { triggerPad(pad.index, velocity / 127f); return }
        // otherwise chromatic keyboard
        triggerKey(note, velocity / 127f)
    }

    private fun routeNoteOff(channel: Int, note: Int) {
        val pad = project.pads.firstOrNull { it.midiNote == note }
        if (pad != null) {
            if (pad.playMode == PlayMode.HOLD) NativeAudio.nativeNoteOff(1000 + pad.index)
        } else {
            NativeAudio.nativeNoteOff(note)
        }
    }

    // ---------- triggering ----------

    fun triggerPad(index: Int, velocity: Float = 1f) {
        val pad = project.pads[index]
        if (pad.sampleFile == null) return
        NativeAudio.nativeTriggerPad(
            index, pad.chokeGroup, pad.playMode == PlayMode.ONE_SHOT,
            pad.volume * velocity, pad.pan, pad.pitchSemitones, pad.trimStart, pad.trimEnd
        )
        sequencer.record { triggerPad(index, velocity) }
    }

    fun triggerKey(note: Int, velocity: Float = 1f) {
        val kb = project.keyboard
        if (kb.sampleFile == null) return
        NativeAudio.nativeTriggerKey(
            note, kb.rootNote, kb.volume * velocity,
            kb.attackMs, kb.decayMs, kb.sustain, kb.releaseMs
        )
        sequencer.record { triggerKey(note, velocity) }
    }

    fun keyOff(note: Int) = NativeAudio.nativeNoteOff(note)

    // ---------- recording samples ----------

    fun recordPad(index: Int) {
        val dir = store.samplesDir(project.name)
        val out = File(dir, "pad_${index}_${System.currentTimeMillis()}.wav")
        _ui.value = _ui.value.copy(recordingPadIndex = index)
        recorder.start(out) { lvl -> _ui.value = _ui.value.copy(micLevel = lvl) }
        pendingPadFile = index to out
    }

    private var pendingPadFile: Pair<Int, File>? = null

    fun stopRecordPad() {
        viewModelScope.launch {
            recorder.stop()
            pendingPadFile?.let { (index, file) ->
                NativeAudio.nativeLoadSample(index, file.absolutePath)
                project.pads[index].sampleFile = file.name
                store.save(project)
            }
            pendingPadFile = null
            _ui.value = _ui.value.copy(
                recordingPadIndex = null, micLevel = 0f, project = project.copy()
            )
        }
    }

    // ---------- MIDI learn ----------

    fun startLearn(target: LearnTarget) { _ui.value = _ui.value.copy(learning = target) }
    fun cancelLearn() { _ui.value = _ui.value.copy(learning = null) }

    // ---------- transport ----------

    fun toggleRecordSequence() {
        if (sequencer.isRecording) {
            sequencer.stopRecording()
            _ui.value = _ui.value.copy(seqRecording = false)
        } else {
            sequencer.bpm = project.bpm
            sequencer.startRecording()
            _ui.value = _ui.value.copy(seqRecording = true)
        }
    }

    fun togglePlay() {
        if (sequencer.isPlaying) { sequencer.stop(); _ui.value = _ui.value.copy(playing = false) }
        else { sequencer.bpm = project.bpm; sequencer.play(); _ui.value = _ui.value.copy(playing = true) }
    }

    fun setBpm(bpm: Int) {
        project.bpm = bpm.coerceIn(60, 200)
        _ui.value = _ui.value.copy(project = project.copy())
    }

    override fun onCleared() {
        midi.close()
        sequencer.stop()
        NativeAudio.stop()
        super.onCleared()
    }
}
