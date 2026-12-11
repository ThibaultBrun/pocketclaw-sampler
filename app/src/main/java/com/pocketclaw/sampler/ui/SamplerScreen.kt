package com.pocketclaw.sampler.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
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

/** Top-level studio screen: transport + pads + chromatic keyboard. */
@Composable
fun SamplerScreen(vm: SamplerViewModel) {
    val state by vm.ui.collectAsState()

    Column(
        Modifier
            .fillMaxSize()
            .background(StudioBg)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TransportBar(state, vm)
        Row(
            Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PadGrid(state, vm, Modifier.weight(1f).fillMaxHeight())
            Spacer(Modifier.width(2.dp))
        }
        ChromaticKeyboard(vm, Modifier.fillMaxWidth().height(120.dp))
    }

    if (state.learning != null) {
        AlertDialog(
            onDismissRequest = { vm.cancelLearn() },
            confirmButton = {
                TextButton(onClick = { vm.cancelLearn() }) { Text("Annuler") }
            },
            title = { Text("MIDI Learn") },
            text = { Text("Appuie sur un pad ou une touche de ton Akai MPK Mini…") }
        )
    }
}

@Composable
private fun TransportBar(state: UiState, vm: SamplerViewModel) {
    Surface(color = StudioSurface, shape = RoundedCornerShape(12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconButton(onClick = { vm.togglePlay() }) {
                Icon(
                    if (state.playing) Icons.Default.Stop else Icons.Default.PlayArrow,
                    "play", tint = StudioAccent
                )
            }
            IconButton(onClick = { vm.toggleRecordSequence() }) {
                Icon(
                    Icons.Default.FiberManualRecord, "rec",
                    tint = if (state.seqRecording) StudioAccent2 else StudioText
                )
            }
            Text("${state.project.bpm} BPM", color = StudioText, fontWeight = FontWeight.Bold)
            Slider(
                value = state.project.bpm.toFloat(),
                onValueChange = { vm.setBpm(it.toInt()) },
                valueRange = 60f..200f,
                modifier = Modifier.weight(1f)
            )
            val dev = state.midiDevice
            Text(
                dev ?: "Pas de MIDI",
                color = if (dev != null) StudioAccent else Color.Gray,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun PadGrid(state: UiState, vm: SamplerViewModel, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in 0 until 2) {
            Row(
                Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (col in 0 until 4) {
                    val idx = row * 4 + col
                    Pad(idx, state, vm, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun Pad(index: Int, state: UiState, vm: SamplerViewModel, modifier: Modifier) {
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
        modifier = modifier.pointerInput(index, hasSample) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    vm.triggerPad(index)
                    tryAwaitRelease()
                    pressed = false
                },
                onLongPress = { vm.startLearn(LearnTarget.Pad(index)) }
            )
        }
    ) {
        Column(
            Modifier.fillMaxSize().padding(8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(pad.name, color = StudioText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                AssistChipTiny(if (isRec) "● REC" else "REC MIC") {
                    if (isRec) vm.stopRecordPad() else vm.recordPad(index)
                }
            }
        }
    }
}

@Composable
private fun AssistChipTiny(label: String, onClick: () -> Unit) {
    Surface(
        color = Color(0xFF30303C),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.pointerInput(Unit) { detectTapGestures(onTap = { onClick() }) }
    ) {
        Text(label, color = StudioText, fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

/** Simple one-octave chromatic keyboard (C..B) that triggers the kb instrument. */
@Composable
private fun ChromaticKeyboard(vm: SamplerViewModel, modifier: Modifier) {
    val base = 60 // C4
    val whites = listOf(0, 2, 4, 5, 7, 9, 11, 12)
    Surface(color = StudioSurface, shape = RoundedCornerShape(12.dp), modifier = modifier) {
        Row(Modifier.fillMaxSize().padding(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            whites.forEach { semis ->
                val note = base + semis
                var down by remember { mutableStateOf(false) }
                Surface(
                    color = if (down) PadActive else Color(0xFFEDEDED),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.weight(1f).fillMaxHeight().pointerInput(note) {
                        detectTapGestures(onPress = {
                            down = true; vm.triggerKey(note)
                            tryAwaitRelease(); vm.keyOff(note); down = false
                        })
                    }
                ) {}
            }
        }
    }
}
