package com.pocketclaw.sampler.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketclaw.sampler.audio.NativeAudio
import com.pocketclaw.sampler.model.KnobTarget

/** Top-level studio screen. [onImport] launches the file picker for a target. */
@Composable
fun SamplerScreen(vm: SamplerViewModel, onImport: (target: Int) -> Unit) {
    val state by vm.ui.collectAsState()
    var showProjects by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().background(StudioBg).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TransportBar(state, vm) { showProjects = true }
        TrackLanes(state, vm)
        Row(Modifier.fillMaxWidth().weight(1f)) {
            PadGrid(state, vm, onImport, Modifier.fillMaxWidth().fillMaxHeight())
        }
        ChromaticKeyboard(vm, onImport, Modifier.fillMaxWidth().height(110.dp))
    }

    when (val learn = state.learning) {
        null -> {}
        else -> AlertDialog(
            onDismissRequest = { vm.cancelLearn() },
            confirmButton = { TextButton(onClick = { vm.cancelLearn() }) { Text("Annuler") } },
            title = { Text("MIDI Learn") },
            text = {
                Text(
                    if (learn is LearnTarget.Knob) "Tourne un potard de ton Akai MPK Mini…"
                    else "Appuie sur un pad ou une touche de ton Akai MPK Mini…"
                )
            }
        )
    }

    state.editingPad?.let { idx ->
        PadEditorDialog(idx, state, vm, onImport)
    }

    if (showProjects) {
        ProjectDialog(state, vm) { showProjects = false }
    }
}

@Composable
private fun TransportBar(state: UiState, vm: SamplerViewModel, onOpenProjects: () -> Unit) {
    Surface(color = StudioSurface, shape = RoundedCornerShape(12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = { vm.togglePlay() }) {
                Icon(if (state.playing) Icons.Default.Stop else Icons.Default.PlayArrow,
                    "play", tint = StudioAccent)
            }
            IconButton(onClick = { vm.toggleRecordSequence() }) {
                Icon(Icons.Default.FiberManualRecord, "rec",
                    tint = if (state.seqRecording) StudioAccent2 else StudioText)
            }
            Text("${state.project.bpm}", color = StudioText, fontWeight = FontWeight.Bold)
            Slider(value = state.project.bpm.toFloat(), onValueChange = { vm.setBpm(it.toInt()) },
                valueRange = 60f..200f, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.exportMixdown() }) {
                Icon(Icons.Default.Save, "export", tint = StudioAccent)
                Spacer(Modifier.width(4.dp)); Text("WAV", color = StudioText, fontSize = 12.sp)
            }
            Chip("Projets") { onOpenProjects() }
            val dev = state.midiDevice
            Text(dev ?: "no MIDI", color = if (dev != null) StudioAccent else Color.Gray, fontSize = 11.sp)
        }
    }
    if (state.lastMixdownPath != null) {
        Text("Exporté : ${state.lastMixdownPath}", color = StudioAccent, fontSize = 10.sp)
    }
}

@Composable
private fun TrackLanes(state: UiState, vm: SamplerViewModel) {
    if (state.tracks.isEmpty()) return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(state.tracks) { t ->
            Surface(color = StudioSurface, shape = RoundedCornerShape(8.dp)) {
                Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t.name, color = StudioText, fontSize = 11.sp)
                    Spacer(Modifier.width(6.dp))
                    MiniToggle("M", t.muted, StudioAccent2) { vm.toggleMute(t.id) }
                    MiniToggle("S", t.solo, StudioAccent) { vm.toggleSolo(t.id) }
                    MiniToggle("✕", false, Color.Gray) { vm.clearTrack(t.id) }
                }
            }
        }
    }
}

@Composable
private fun MiniToggle(label: String, on: Boolean, onColor: Color, onClick: () -> Unit) {
    Surface(
        color = if (on) onColor else Color(0xFF30303C),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.padding(horizontal = 2.dp).clickable { onClick() }
    ) {
        Text(label, color = if (on) Color.Black else StudioText, fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

@Composable
private fun PadGrid(state: UiState, vm: SamplerViewModel, onImport: (Int) -> Unit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in 0 until 2) {
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (col in 0 until 4) {
                    val idx = row * 4 + col
                    Pad(idx, state, vm, onImport, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun Pad(index: Int, state: UiState, vm: SamplerViewModel, onImport: (Int) -> Unit, modifier: Modifier) {
    val pad = state.project.pads[index]
    val isRec = state.recordingPadIndex == index
    val hasSample = pad.sampleFile != null
    var pressed by remember { mutableStateOf(false) }

    Surface(
        color = when {
            isRec -> StudioAccent2
            pressed -> PadActive
            hasSample -> StudioSurface
            else -> PadIdle
        },
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.SpaceBetween) {
            // The trigger zone: only this area plays/edits the pad, so the
            // MIC/IMP chips below stay independently tappable.
            Box(
                Modifier.fillMaxWidth().weight(1f).pointerInput(index, hasSample) {
                    detectTapGestures(
                        onPress = { pressed = true; vm.triggerPad(index); tryAwaitRelease(); pressed = false },
                        onLongPress = { vm.startLearn(LearnTarget.Pad(index)) },
                        onDoubleTap = { vm.openPadEditor(index) }
                    )
                }
            ) {
                Text(pad.name, color = StudioText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(
                    if (isRec) "■ STOP" else "MIC",
                    color = if (isRec) StudioAccent2 else Color(0xFF30303C)
                ) { if (isRec) vm.stopRecordPad() else vm.recordPad(index) }
                Chip("IMP") { onImport(index) }
            }
        }
    }
}

@Composable
private fun Chip(label: String, color: Color = Color(0xFF30303C), onClick: () -> Unit) {
    // Real clickable surface with ripple; reliable hit testing, won't be eaten
    // by a parent gesture detector.
    Surface(
        color = color,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(label, color = StudioText, fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

@Composable
private fun PadEditorDialog(index: Int, state: UiState, vm: SamplerViewModel, onImport: (Int) -> Unit) {
    val pad = state.project.pads[index]
    AlertDialog(
        onDismissRequest = { vm.closePadEditor() },
        confirmButton = { TextButton(onClick = { vm.closePadEditor() }) { Text("OK") } },
        title = { Text(pad.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WaveformEditor(
                    peaks = state.waveformPeaks,
                    trimStart = pad.trimStart,
                    trimEnd = pad.trimEnd,
                    onTrimChange = { s, e -> vm.setPadTrim(index, s, e) }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Importer") { onImport(index) }
                    Chip("Knob→Pitch") { vm.startLearn(LearnTarget.Knob(KnobTarget.PAD_PITCH, index)) }
                }
            }
        }
    )
}

/**
 * Full chromatic keyboard (white + black keys) that plays the keyboard
 * instrument, pitch-shifted per note. Includes REC MIC to record a sound and
 * harmonise it across all keys, plus octave shift.
 */
@Composable
private fun ChromaticKeyboard(vm: SamplerViewModel, onImport: (Int) -> Unit, modifier: Modifier) {
    val state by vm.ui.collectAsState()
    var octave by remember { mutableStateOf(5) }          // octave 5 => base C = 60
    val base = octave * 12
    val isRec = state.recordingKeyboard

    // semitone offsets within an octave for white and black keys
    val whites = listOf(0, 2, 4, 5, 7, 9, 11, 12)
    // black-key semitone + its position between white keys (index of left white)
    val blacks = listOf(1 to 0, 3 to 1, 6 to 3, 8 to 4, 10 to 5)

    Surface(color = StudioSurface, shape = RoundedCornerShape(12.dp), modifier = modifier) {
        Column(Modifier.fillMaxSize().padding(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Chip(if (isRec) "■ STOP" else "REC MIC",
                    color = if (isRec) StudioAccent2 else Color(0xFF30303C)) {
                    if (isRec) vm.stopRecordKeyboard() else vm.recordKeyboard()
                }
                Chip("IMP") { onImport(NativeAudio.KEYBOARD_ID) }
                Chip("Oct -") { if (octave > 2) octave-- }
                Text("C$octave", color = StudioText, fontSize = 11.sp)
                Chip("Oct +") { if (octave < 7) octave++ }
                val ts = state.project.keyboard.timeStretch
                Chip(if (ts) "⏱ Stretch" else "Repitch",
                    color = if (ts) StudioAccent else Color(0xFF30303C)) { vm.toggleTimeStretch() }
                Chip("Knob→Atk") { vm.startLearn(LearnTarget.Knob(KnobTarget.KB_ATTACK)) }
            }
            Spacer(Modifier.height(4.dp))
            // white keys as the base row; black keys overlaid on top
            Box(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    whites.forEach { semis ->
                        KeyboardKey(vm, base + semis, white = true, Modifier.weight(1f).fillMaxHeight())
                    }
                }
                // black keys: positioned at ~ (leftWhite+0.72)/8 of the width
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val unit = maxWidth / 8f
                    blacks.forEach { (semis, leftWhite) ->
                        Box(
                            Modifier
                                .offset(x = unit * (leftWhite + 0.68f))
                                .width(unit * 0.62f)
                                .fillMaxHeight(0.6f)
                        ) {
                            KeyboardKey(vm, base + semis, white = false, Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboardKey(vm: SamplerViewModel, note: Int, white: Boolean, modifier: Modifier) {
    var down by remember { mutableStateOf(false) }
    Surface(
        color = if (down) PadActive else if (white) Color(0xFFEDEDED) else Color(0xFF101014),
        shape = RoundedCornerShape(if (white) 6.dp else 4.dp),
        modifier = modifier.pointerInput(note) {
            detectTapGestures(onPress = {
                down = true; vm.triggerKey(note); tryAwaitRelease(); vm.keyOff(note); down = false
            })
        }
    ) {}
}

@Composable
private fun ProjectDialog(state: UiState, vm: SamplerViewModel, onClose: () -> Unit) {
    var name by remember { mutableStateOf(state.project.name) }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = { vm.saveProject(name); onClose() }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Fermer") } },
        title = { Text("Projets") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Nom du projet") }, singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Nouveau") { vm.newProject("Kit ${state.projectList.size + 1}") }
                }
                if (state.projectList.isNotEmpty()) {
                    Text("Charger :", color = StudioText, fontSize = 12.sp)
                    state.projectList.forEach { p ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(p, color = StudioText, fontSize = 13.sp,
                                modifier = Modifier.clickable { vm.loadProject(p); onClose() })
                            Chip("✕") { vm.deleteProject(p) }
                        }
                    }
                }
                state.savedMsg?.let { Text(it, color = StudioAccent, fontSize = 11.sp) }
            }
        }
    )
}
