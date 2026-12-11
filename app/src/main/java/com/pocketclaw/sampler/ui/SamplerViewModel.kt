package com.pocketclaw.sampler.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketclaw.sampler.audio.MicRecorder
import com.pocketclaw.sampler.audio.NativeAudio
import com.pocketclaw.sampler.audio.Sequencer
import com.pocketclaw.sampler.data.FactoryKits
import com.pocketclaw.sampler.data.ProjectStore
import com.pocketclaw.sampler.midi.MidiEvent
import com.pocketclaw.sampler.midi.MidiManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import com.pocketclaw.sampler.audio.AudioDecoder
import com.pocketclaw.sampler.model.KnobMapping
import com.pocketclaw.sampler.model.KnobTarget
import com.pocketclaw.sampler.model.PlayMode
import com.pocketclaw.sampler.model.Project
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** What the MIDI-Learn system is currently waiting to bind. */
sealed class LearnTarget {
    data class Pad(val index: Int) : LearnTarget()
    object Keyboard : LearnTarget()
    data class Knob(val target: KnobTarget, val padIndex: Int = -1) : LearnTarget()
}

data class UiState(
    val project: Project = Project(),
    val midiDevice: String? = null,
    val engineReady: Boolean = false,
    val recordingPadIndex: Int? = null,
    val recordingKeyboard: Boolean = false,
    val micLevel: Float = 0f,
    val learning: LearnTarget? = null,
    val playing: Boolean = false,
    val seqRecording: Boolean = false,
    val currentBeat: Int = 0,
    val editingPad: Int? = null,
    val waveformPeaks: FloatArray = FloatArray(0),
    val lastMixdownPath: String? = null,
    val tracks: List<TrackInfo> = emptyList(),
    val projectList: List<String> = emptyList(),
    val savedMsg: String? = null
)

data class TrackInfo(val id: Int, val name: String, val muted: Boolean, val solo: Boolean)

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

        // Reopen the last project, or install a default factory kit on very
        // first launch so the user never starts from an empty page.
        val last = store.lastProject()
        if (last != null) loadProject(last)
        else if (store.list().isEmpty()) loadFactoryKit(FactoryKits.kits.first())
        refreshProjectList()
    }

    // ---------- factory kits / default sounds ----------

    val factoryKits get() = FactoryKits.kits

    fun loadFactoryKit(kit: FactoryKits.Kit) {
        viewModelScope.launch(Dispatchers.IO) {
            val name = "${kit.displayName}"
            val p = FactoryKits.install(getApplication(), store, kit, name)
            store.save(p)
            NativeAudio.nativeAllNotesOff()
            reloadSamplesIntoEngine(p)
            store.rememberLast(name)
            withContext(Dispatchers.Main) {
                refreshProjectList()
                _ui.value = _ui.value.copy(project = p, savedMsg = "Kit chargé : ${kit.displayName}")
            }
        }
    }

    // ---------- project management ----------

    /** Loads all of a pad/keyboard sample into the native engine. */
    private fun reloadSamplesIntoEngine(p: Project) {
        val dir = store.samplesDir(p.name)
        p.pads.forEachIndexed { i, pad ->
            pad.sampleFile?.let { f ->
                val file = File(dir, f)
                if (file.exists()) NativeAudio.nativeLoadSample(i, file.absolutePath)
            }
        }
        p.keyboard.sampleFile?.let { f ->
            val file = File(dir, f)
            if (file.exists()) NativeAudio.nativeLoadSample(NativeAudio.KEYBOARD_ID, file.absolutePath)
        }
    }

    fun saveProject(name: String? = null) {
        name?.let { newName ->
            if (newName.isNotBlank() && newName != project.name) {
                // rename: copy samples dir content under the new name
                val old = project.name
                project.name = newName
                store.samplesDir(newName) // ensure dir exists
                store.projectDir(old).resolve("samples").copyRecursively(
                    store.samplesDir(newName), overwrite = true
                )
            }
        }
        store.save(project)
        store.rememberLast(project.name)
        refreshProjectList()
        _ui.value = _ui.value.copy(project = project.copy(), savedMsg = "Enregistré : ${project.name}")
    }

    fun loadProject(name: String) {
        val loaded = store.load(name) ?: return
        NativeAudio.nativeAllNotesOff()
        reloadSamplesIntoEngine(loaded)
        store.rememberLast(name)
        _ui.value = _ui.value.copy(project = loaded, savedMsg = "Projet : $name")
    }

    fun newProject(name: String) {
        val p = Project(name = name.ifBlank { "Kit ${System.currentTimeMillis() % 1000}" })
        NativeAudio.nativeAllNotesOff()
        sequencer.clearAll()
        store.save(p); store.rememberLast(p.name)
        refreshProjectList()
        _ui.value = _ui.value.copy(project = p, tracks = emptyList(), savedMsg = "Nouveau : ${p.name}")
    }

    fun deleteProject(name: String) { store.delete(name); refreshProjectList() }

    private fun refreshProjectList() {
        _ui.value = _ui.value.copy(projectList = store.list())
    }

    // ---------- MIDI routing + learn ----------

    private fun handleMidi(ev: MidiEvent) {
        val learn = _ui.value.learning
        if (learn != null) {
            when {
                learn is LearnTarget.Knob && ev is MidiEvent.ControlChange -> {
                    applyKnobLearn(learn, ev.cc)
                    _ui.value = _ui.value.copy(learning = null); return
                }
                ev is MidiEvent.NoteOn -> {
                    applyLearn(learn, ev.channel, ev.note)
                    _ui.value = _ui.value.copy(learning = null); return
                }
            }
        }
        when (ev) {
            is MidiEvent.NoteOn -> routeNoteOn(ev.channel, ev.note, ev.velocity)
            is MidiEvent.NoteOff -> routeNoteOff(ev.channel, ev.note)
            is MidiEvent.ControlChange -> applyKnob(ev.cc, ev.value)
        }
    }

    private fun applyKnobLearn(target: LearnTarget.Knob, cc: Int) {
        project.knobMappings.removeAll { it.cc == cc }
        project.knobMappings.add(KnobMapping(cc, target.target, target.padIndex))
        store.save(project)
        _ui.value = _ui.value.copy(project = project.copy())
    }

    /** Apply an incoming CC value (0..127) to whatever parameter it's mapped to. */
    private fun applyKnob(cc: Int, value: Int) {
        val m = project.knobMappings.firstOrNull { it.cc == cc } ?: return
        val norm = value / 127f
        when (m.target) {
            KnobTarget.MASTER_VOLUME -> project.keyboard.volume = norm
            KnobTarget.KB_ATTACK -> project.keyboard.attackMs = norm * 500f
            KnobTarget.KB_RELEASE -> project.keyboard.releaseMs = 5f + norm * 1000f
            KnobTarget.KB_PITCH -> project.keyboard.rootNote = 48 + (norm * 24).toInt()
            KnobTarget.PAD_PITCH -> if (m.padIndex in 0..7)
                project.pads[m.padIndex].pitchSemitones = (-12 + (norm * 24).toInt())
            KnobTarget.NONE -> {}
        }
        _ui.value = _ui.value.copy(project = project.copy())
    }

    private fun applyLearn(target: LearnTarget, channel: Int, note: Int) {
        when (target) {
            is LearnTarget.Pad -> {
                project.pads[target.index].midiNote = note
                store.save(project)
            }
            LearnTarget.Keyboard -> { /* keyboard listens to all notes on ch1 */ }
            is LearnTarget.Knob -> { /* knob learn handled via applyKnobLearn (CC path) */ }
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
        if (kb.timeStretch) {
            NativeAudio.nativeTriggerKeyStretched(
                note, kb.rootNote, kb.volume * velocity,
                kb.attackMs, kb.decayMs, kb.sustain, kb.releaseMs
            )
        } else {
            NativeAudio.nativeTriggerKey(
                note, kb.rootNote, kb.volume * velocity,
                kb.attackMs, kb.decayMs, kb.sustain, kb.releaseMs
            )
        }
        sequencer.record { triggerKey(note, velocity) }
    }

    fun toggleTimeStretch() {
        project.keyboard.timeStretch = !project.keyboard.timeStretch
        NativeAudio.nativeClearStretchCache()
        store.save(project)
        _ui.value = _ui.value.copy(project = project.copy())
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
                // auto-trim leading/trailing silence before loading
                withContext(Dispatchers.IO) {
                    NativeAudio.nativeAutoTrimWav(file.absolutePath, 0.02f)
                    NativeAudio.nativeNormalizeWav(file.absolutePath, 0.2f) // ~-14 dBFS
                }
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

    // Record a mic sample for the CHROMATIC KEYBOARD, then spread it over the
    // keys with pitch-shifting. rootNote is kept at its current value so the
    // recorded pitch sounds natural around that key.
    private var pendingKeyboardFile: File? = null

    fun recordKeyboard() {
        val dir = store.samplesDir(project.name)
        val out = File(dir, "kb_${System.currentTimeMillis()}.wav")
        _ui.value = _ui.value.copy(recordingKeyboard = true)
        recorder.start(out) { lvl -> _ui.value = _ui.value.copy(micLevel = lvl) }
        pendingKeyboardFile = out
    }

    fun stopRecordKeyboard() {
        viewModelScope.launch {
            recorder.stop()
            pendingKeyboardFile?.let { file ->
                withContext(Dispatchers.IO) {
                    NativeAudio.nativeAutoTrimWav(file.absolutePath, 0.02f)
                    NativeAudio.nativeNormalizeWav(file.absolutePath, 0.2f)
                }
                NativeAudio.nativeLoadSample(NativeAudio.KEYBOARD_ID, file.absolutePath)
                NativeAudio.nativeClearStretchCache()
                project.keyboard.sampleFile = file.name
                store.save(project)
            }
            pendingKeyboardFile = null
            _ui.value = _ui.value.copy(
                recordingKeyboard = false, micLevel = 0f, project = project.copy()
            )
        }
    }

    // ---------- import ----------

    fun importSample(padIndex: Int, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val decoded = AudioDecoder.decode(getApplication(), uri) ?: return@launch
            val id = if (padIndex == NativeAudio.KEYBOARD_ID) NativeAudio.KEYBOARD_ID else padIndex
            NativeAudio.nativeLoadFloatSample(id, decoded.floats, decoded.channels, decoded.sampleRate)
            // also persist a wav copy so the kit stays self-contained
            val dir = store.samplesDir(project.name)
            val name = "import_${id}_${System.currentTimeMillis()}.wav"
            if (padIndex == NativeAudio.KEYBOARD_ID) {
                project.keyboard.sampleFile = name; NativeAudio.nativeClearStretchCache()
            } else project.pads[padIndex].sampleFile = name
            store.save(project)
            withContext(Dispatchers.Main) { _ui.value = _ui.value.copy(project = project.copy()) }
        }
    }

    // ---------- waveform / trim editor ----------

    fun openPadEditor(index: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val pad = project.pads[index]
            val file = pad.sampleFile?.let { File(store.samplesDir(project.name), it) }
            val peaks = if (file != null && file.exists())
                NativeAudio.nativeWaveformPeaks(file.absolutePath, 256) else FloatArray(0)
            withContext(Dispatchers.Main) {
                _ui.value = _ui.value.copy(editingPad = index, waveformPeaks = peaks)
            }
        }
    }

    fun closePadEditor() { _ui.value = _ui.value.copy(editingPad = null, waveformPeaks = FloatArray(0)) }

    fun setPadTrim(index: Int, start: Float, end: Float) {
        project.pads[index].trimStart = start
        project.pads[index].trimEnd = end
        store.save(project)
        _ui.value = _ui.value.copy(project = project.copy())
    }

    fun setPadVolume(index: Int, v: Float) {
        project.pads[index].volume = v.coerceIn(0f, 1f); saveAndPublish()
    }
    fun setPadPan(index: Int, v: Float) {
        project.pads[index].pan = v.coerceIn(-1f, 1f); saveAndPublish()
    }
    fun setPadPitch(index: Int, semis: Int) {
        project.pads[index].pitchSemitones = semis.coerceIn(-12, 12); saveAndPublish()
    }
    fun togglePadMode(index: Int) {
        val p = project.pads[index]
        p.playMode = if (p.playMode == PlayMode.ONE_SHOT) PlayMode.HOLD else PlayMode.ONE_SHOT
        saveAndPublish()
    }
    private fun saveAndPublish() {
        store.save(project)
        _ui.value = _ui.value.copy(project = project.copy())
    }

    // ---------- mixdown export ----------

    fun exportMixdown() {
        viewModelScope.launch {
            // play the loop once while capturing, then write to Music/
            NativeAudio.nativeStartCapture()
            sequencer.bpm = project.bpm
            sequencer.play()
            // capture the configured number of bars (one full loop)
            val loopMs = (60_000.0 / project.bpm * 4 * sequencer.bars).toLong()
            kotlinx.coroutines.delay(loopMs + 200)
            sequencer.stop()
            val musicDir = if (Build.VERSION.SDK_INT >= 29)
                File(getApplication<Application>().getExternalFilesDir(Environment.DIRECTORY_MUSIC), "")
            else Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
            musicDir?.mkdirs()
            val out = File(musicDir, "${project.name}_${System.currentTimeMillis()}.wav")
            val frames = withContext(Dispatchers.IO) {
                NativeAudio.nativeStopCaptureToWav(out.absolutePath)
            }
            _ui.value = _ui.value.copy(
                playing = false,
                lastMixdownPath = if (frames > 0) out.absolutePath else null
            )
        }
    }

    // ---------- tracks (mute / solo / clear) ----------

    private fun publishTracks() {
        _ui.value = _ui.value.copy(tracks = sequencer.tracks.map {
            TrackInfo(it.id, it.name, it.muted, it.solo)
        })
    }

    fun toggleMute(id: Int) {
        val t = sequencer.tracks.firstOrNull { it.id == id } ?: return
        sequencer.setMuted(id, !t.muted); publishTracks()
    }

    fun toggleSolo(id: Int) {
        val t = sequencer.tracks.firstOrNull { it.id == id } ?: return
        sequencer.setSolo(id, !t.solo); publishTracks()
    }

    fun clearTrack(id: Int) { sequencer.clearTrack(id); publishTracks() }

    // ---------- MIDI learn ----------

    fun startLearn(target: LearnTarget) { _ui.value = _ui.value.copy(learning = target) }
    fun cancelLearn() { _ui.value = _ui.value.copy(learning = null) }

    // ---------- transport ----------

    fun toggleRecordSequence() {
        if (sequencer.isRecording) {
            sequencer.stopRecording()
            _ui.value = _ui.value.copy(seqRecording = false)
            publishTracks()
        } else {
            sequencer.bpm = project.bpm
            sequencer.startRecording()
            _ui.value = _ui.value.copy(seqRecording = true)
            publishTracks()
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
