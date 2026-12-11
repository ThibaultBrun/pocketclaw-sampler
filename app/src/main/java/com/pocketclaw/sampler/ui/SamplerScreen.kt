package com.pocketclaw.sampler.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketclaw.sampler.audio.NativeAudio
import com.pocketclaw.sampler.model.KnobTarget
import com.pocketclaw.sampler.model.PlayMode

@Composable
fun SamplerScreen(vm: SamplerViewModel, onImport: (target: Int) -> Unit) {
    val state by vm.ui.collectAsState()
    var showProjects by remember { mutableStateOf(false) }
    var editMode by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().background(StudioBg)
    ) {
        HeaderBar(state, editMode, onToggleMode = { editMode = !editMode }) { showProjects = true }
        TransportStrip(state, vm)
        TrackLanes(state, vm)
        Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 10.dp)) {
            PadGrid(state, vm, editMode, onImport, Modifier.fillMaxSize())
        }
        ChromaticKeyboard(vm, onImport, Modifier.fillMaxWidth().height(120.dp).padding(10.dp))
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

    state.editingPad?.let { idx -> PadEditorDialog(idx, state, vm, onImport) }
    if (showProjects) ProjectDialog(state, vm) { showProjects = false }
}

// ---------------- Header ----------------

@Composable
private fun HeaderBar(state: UiState, editMode: Boolean, onToggleMode: () -> Unit, onOpenProjects: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(HeaderGradient)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(26.dp).clip(RoundedCornerShape(7.dp))
                .background(StudioAccent), contentAlignment = Alignment.Center
        ) { Text("PC", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Black) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(state.project.name, color = StudioText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                LevelMeter(state.micLevel)
                Spacer(Modifier.width(8.dp))
                StatusDot("MIDI", state.midiDevice != null, state.midiDevice ?: "no MIDI")
            }
        }
        // PLAY / EDIT segmented toggle
        ModeToggle(editMode, onToggleMode)
        Spacer(Modifier.width(8.dp))
        Surface(color = StudioSurfaceHi, shape = CircleShape,
            modifier = Modifier.clickable { onOpenProjects() }) {
            Icon(Icons.Default.FolderOpen, "projets", tint = StudioAccent,
                modifier = Modifier.padding(8.dp).size(18.dp))
        }
    }
}

@Composable
private fun ModeToggle(editMode: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).background(StudioSurfaceHi)
            .clickable { onToggle() }.padding(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SegLabel("PLAY", !editMode, StudioAccent)
        SegLabel("EDIT", editMode, StudioAmber)
    }
}

@Composable
private fun SegLabel(text: String, active: Boolean, color: Color) {
    Box(
        Modifier.clip(RoundedCornerShape(16.dp))
            .background(if (active) color else Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(text, color = if (active) Color.Black else StudioMuted,
            fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LevelMeter(level: Float) {
    val anim by animateFloatAsState(level.coerceIn(0f, 1f), label = "lvl")
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        val bars = 10
        repeat(bars) { i ->
            val on = anim * bars > i
            val c = when {
                i >= 8 -> StudioAccent2
                i >= 6 -> StudioAmber
                else -> StudioAccent
            }
            Box(
                Modifier.width(3.dp).height((6 + i * 2).dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(if (on) c else StudioStroke)
            )
        }
    }
}

@Composable
private fun StatusDot(label: String, on: Boolean, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape)
            .background(if (on) StudioAccent else StudioMuted))
        Spacer(Modifier.width(5.dp))
        Text(if (on) detail else "$label off",
            color = if (on) StudioText else StudioMuted, fontSize = 11.sp)
    }
}

// ---------------- Transport ----------------

@Composable
private fun TransportStrip(state: UiState, vm: SamplerViewModel) {
    Surface(color = StudioBg2, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RoundIcon(if (state.playing) Icons.Default.Stop else Icons.Default.PlayArrow,
                if (state.playing) StudioAccent2 else StudioAccent) { vm.togglePlay() }
            RoundIcon(Icons.Default.FiberManualRecord,
                if (state.seqRecording) StudioAccent2 else StudioSurfaceHi,
                iconTint = if (state.seqRecording) Color.White else StudioAccent2) { vm.toggleRecordSequence() }

            // compact BPM stepper (frees the whole slider row)
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepBtn("-") { vm.setBpm(state.project.bpm - 1) }
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 6.dp)) {
                    Text("${state.project.bpm}", color = StudioText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("BPM", color = StudioMuted, fontSize = 8.sp, letterSpacing = 1.sp)
                }
                StepBtn("+") { vm.setBpm(state.project.bpm + 1) }
            }

            Spacer(Modifier.weight(1f))

            // beat indicator
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(4) { i ->
                    val on = (state.currentBeat % 4) == i && state.playing
                    Box(Modifier.size(7.dp).clip(CircleShape)
                        .background(if (on) StudioAccent else StudioStroke))
                }
            }
            PillButton("WAV", StudioAccent) { vm.exportMixdown() }
        }
    }
    state.lastMixdownPath?.let {
        Text("  ✓ exporté : ${it.substringAfterLast('/')}", color = StudioAccent, fontSize = 10.sp)
    }
}

@Composable
private fun StepBtn(label: String, onClick: () -> Unit) {
    Surface(color = StudioSurfaceHi, shape = CircleShape, modifier = Modifier.size(28.dp).clickable { onClick() }) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, color = StudioAccent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, bg: Color,
                      iconTint: Color = Color.Black, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(bg).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = iconTint, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun PillButton(label: String, color: Color, onClick: () -> Unit) {
    Surface(color = color.copy(alpha = 0.15f), shape = RoundedCornerShape(20.dp),
        modifier = Modifier.clickable { onClick() }.border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(20.dp))) {
        Text(label, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
    }
}

// ---------------- Track lanes ----------------

@Composable
private fun TrackLanes(state: UiState, vm: SamplerViewModel) {
    if (state.tracks.isEmpty()) return
    LazyRow(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(state.tracks) { t ->
            Surface(color = StudioSurface, shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioStroke)) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(t.name, color = StudioText, fontSize = 11.sp)
                    Spacer(Modifier.width(6.dp))
                    MiniToggle("M", t.muted, StudioAccent2) { vm.toggleMute(t.id) }
                    MiniToggle("S", t.solo, StudioAccent) { vm.toggleSolo(t.id) }
                    MiniToggle("✕", false, StudioMuted) { vm.clearTrack(t.id) }
                }
            }
        }
    }
}

@Composable
private fun MiniToggle(label: String, on: Boolean, onColor: Color, onClick: () -> Unit) {
    Surface(color = if (on) onColor else StudioSurfaceHi, shape = RoundedCornerShape(6.dp),
        modifier = Modifier.padding(horizontal = 2.dp).clickable { onClick() }) {
        Text(label, color = if (on) Color.Black else StudioText, fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

// ---------------- Pads ----------------

@Composable
private fun PadGrid(state: UiState, vm: SamplerViewModel, editMode: Boolean, onImport: (Int) -> Unit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in 0 until 2) {
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (col in 0 until 4) {
                    Pad(row * 4 + col, state, vm, editMode, onImport, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun Pad(index: Int, state: UiState, vm: SamplerViewModel, editMode: Boolean,
               onImport: (Int) -> Unit, modifier: Modifier) {
    val pad = state.project.pads[index]
    val isRec = state.recordingPadIndex == index
    val hasSample = pad.sampleFile != null
    var pressed by remember { mutableStateOf(false) }

    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                when {
                    isRec -> StudioAccent2.copy(alpha = 0.22f)
                    editMode -> StudioAmber.copy(alpha = 0.10f)
                    else -> StudioBg2
                }
            )
            .border(
                width = if (pressed) 2.dp else 1.dp,
                color = when {
                    isRec -> StudioAccent2
                    pressed -> StudioAccent
                    editMode -> StudioAmber.copy(alpha = 0.5f)
                    hasSample -> StudioAccent.copy(alpha = 0.4f)
                    else -> StudioStroke
                },
                shape = RoundedCornerShape(16.dp)
            )
            .pointerInput(index, hasSample, editMode) {
                detectTapGestures(
                    onPress = {
                        if (editMode) { vm.openPadEditor(index) }
                        else { pressed = true; vm.triggerPad(index); tryAwaitRelease(); pressed = false }
                    }
                )
            }
    ) {
        Box(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${index + 1}", color = StudioMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                if (editMode) Icon(Icons.Default.Edit, null, tint = StudioAmber, modifier = Modifier.size(15.dp))
                else if (hasSample) Box(Modifier.size(7.dp).clip(CircleShape).background(StudioAccent))
            }
            Text(
                when {
                    hasSample -> pad.name
                    editMode -> "appuie pour éditer"
                    else -> "vide"
                },
                color = if (hasSample) StudioText else StudioMuted,
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center)
            )
            if (editMode) {
                Text("EDIT", color = StudioAmber, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp))
            }
        }
    }
}

@Composable
private fun ActionChip(label: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(color = StudioSurfaceHi, shape = RoundedCornerShape(7.dp),
        modifier = modifier.clickable { onClick() }) {
        Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp))
    }
}

@Composable
private fun Chip(label: String, color: Color = StudioSurfaceHi, onClick: () -> Unit) {
    Surface(color = color, shape = RoundedCornerShape(8.dp), modifier = Modifier.clickable { onClick() }) {
        Text(label, color = StudioText, fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

// ---------------- Pad editor ----------------

@Composable
private fun PadEditorDialog(index: Int, state: UiState, vm: SamplerViewModel, onImport: (Int) -> Unit) {
    val pad = state.project.pads[index]
    AlertDialog(
        onDismissRequest = { vm.closePadEditor() },
        confirmButton = { TextButton(onClick = { vm.closePadEditor() }) { Text("OK") } },
        title = { Text("Édition — ${pad.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WaveformEditor(
                    peaks = state.waveformPeaks,
                    trimStart = pad.trimStart,
                    trimEnd = pad.trimEnd,
                    onTrimChange = { s, e -> vm.setPadTrim(index, s, e) }
                )
                LabeledSlider("Volume", pad.volume, 0f, 1f) { vm.setPadVolume(index, it) }
                LabeledSlider("Pan", pad.pan, -1f, 1f) { vm.setPadPan(index, it) }
                LabeledSlider("Pitch", pad.pitchSemitones.toFloat(), -12f, 12f) {
                    vm.setPadPitch(index, it.toInt())
                }
                val isRec = state.recordingPadIndex == index
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip(if (isRec) "■ STOP" else "● REC MIC", if (isRec) StudioAccent2 else StudioSurfaceHi) {
                        if (isRec) vm.stopRecordPad() else vm.recordPad(index)
                    }
                    Chip("Importer") { onImport(index) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip(if (pad.playMode == PlayMode.ONE_SHOT) "One-Shot" else "Hold") {
                        vm.togglePadMode(index)
                    }
                    Chip("Knob→Pitch") { vm.startLearn(LearnTarget.Knob(KnobTarget.PAD_PITCH, index)) }
                }
            }
        }
    )
}

@Composable
private fun LabeledSlider(label: String, value: Float, min: Float, max: Float, onChange: (Float) -> Unit) {
    Column {
        Text("$label: ${"%.2f".format(value)}", color = StudioMuted, fontSize = 11.sp)
        Slider(value = value, onValueChange = onChange, valueRange = min..max,
            colors = SliderDefaults.colors(thumbColor = StudioAccent, activeTrackColor = StudioAccent))
    }
}

// ---------------- Keyboard ----------------

@Composable
private fun ChromaticKeyboard(vm: SamplerViewModel, onImport: (Int) -> Unit, modifier: Modifier) {
    val state by vm.ui.collectAsState()
    var octave by remember { mutableStateOf(5) }
    val base = octave * 12
    val isRec = state.recordingKeyboard
    val ts = state.project.keyboard.timeStretch

    val whites = listOf(0, 2, 4, 5, 7, 9, 11, 12)
    val blacks = listOf(1 to 0, 3 to 1, 6 to 3, 8 to 4, 10 to 5)

    Surface(color = StudioSurface, shape = RoundedCornerShape(14.dp), modifier = modifier,
        border = androidx.compose.foundation.BorderStroke(1.dp, StudioStroke)) {
        Column(Modifier.fillMaxSize().padding(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Chip(if (isRec) "■ STOP" else "● REC", if (isRec) StudioAccent2 else StudioSurfaceHi) {
                    if (isRec) vm.stopRecordKeyboard() else vm.recordKeyboard()
                }
                Chip("IMP") { onImport(NativeAudio.KEYBOARD_ID) }
                Chip("Oct-") { if (octave > 2) octave-- }
                Text("C$octave", color = StudioText, fontSize = 11.sp)
                Chip("Oct+") { if (octave < 7) octave++ }
                Chip(if (ts) "⏱ Stretch" else "Repitch", if (ts) StudioAccent3 else StudioSurfaceHi) {
                    vm.toggleTimeStretch()
                }
            }
            Spacer(Modifier.height(5.dp))
            Box(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    whites.forEach { s -> KeyboardKey(vm, base + s, true, Modifier.weight(1f).fillMaxHeight()) }
                }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val unit = maxWidth / 8f
                    blacks.forEach { (s, left) ->
                        Box(Modifier.offset(x = unit * (left + 0.68f)).width(unit * 0.62f).fillMaxHeight(0.6f)) {
                            KeyboardKey(vm, base + s, false, Modifier.fillMaxSize())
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
    val c by animateColorAsState(
        if (down) StudioAccent else if (white) Color(0xFFF2F3F7) else Color(0xFF0C0D12),
        label = "key"
    )
    Surface(color = c, shape = RoundedCornerShape(if (white) 6.dp else 4.dp),
        modifier = modifier.pointerInput(note) {
            detectTapGestures(onPress = {
                down = true; vm.triggerKey(note); tryAwaitRelease(); vm.keyOff(note); down = false
            })
        }) {}
}

// ---------------- Projects ----------------

@Composable
private fun ProjectDialog(state: UiState, vm: SamplerViewModel, onClose: () -> Unit) {
    var name by remember { mutableStateOf(state.project.name) }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = { vm.saveProject(name); onClose() }) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Fermer") } },
        title = { Text("Projets") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it },
                    label = { Text("Nom du projet") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Vide") { vm.newProject("Kit ${state.projectList.size + 1}") }
                }
                Text("Kits d'usine (sons inclus) :", color = StudioMuted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    vm.factoryKits.forEach { kit ->
                        Chip(kit.displayName, StudioAccent3.copy(alpha = 0.25f)) {
                            vm.loadFactoryKit(kit); onClose()
                        }
                    }
                }
                if (state.projectList.isNotEmpty()) {
                    Text("Charger :", color = StudioMuted, fontSize = 12.sp)
                    state.projectList.forEach { p ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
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
