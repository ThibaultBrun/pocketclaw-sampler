package com.pocketclaw.sampler.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/**
 * Waveform display with two draggable trim handles (start/end). [peaks] is a
 * precomputed 0..1 envelope (from NativeAudio.nativeWaveformPeaks). Trim values
 * are fractions 0..1 reported back via [onTrimChange].
 */
@Composable
fun WaveformEditor(
    peaks: FloatArray,
    trimStart: Float,
    trimEnd: Float,
    onTrimChange: (start: Float, end: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var start by remember(peaks) { mutableStateOf(trimStart) }
    var end by remember(peaks) { mutableStateOf(trimEnd) }
    var width by remember { mutableStateOf(1f) }

    Column(modifier) {
        Text("Trim  (${(start * 100).toInt()}% → ${(end * 100).toInt()}%)",
            color = StudioText, fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(90.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF14141C))
                .pointerInput(peaks) {
                    detectHorizontalDragGestures(
                        onDragStart = { pos -> draggingEnd = abs(pos.x / width - end) < abs(pos.x / width - start) }
                    ) { change, _ ->
                        val x = (change.position.x / width).coerceIn(0f, 1f)
                        if (draggingEnd) end = x.coerceAtLeast(start + 0.01f)
                        else start = x.coerceAtMost(end - 0.01f)
                        onTrimChange(start, end)
                    }
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                width = size.width
                drawWave(peaks)
                // dim outside trim
                drawRect(Color(0xCC000000), size = size.copy(width = start * size.width))
                drawRect(
                    Color(0xCC000000),
                    topLeft = Offset(end * size.width, 0f),
                    size = size.copy(width = (1f - end) * size.width)
                )
                // handles
                drawHandle(start * size.width, StudioAccent)
                drawHandle(end * size.width, StudioAccent2)
            }
        }
    }
}

private var draggingEnd = false

private fun DrawScope.drawWave(peaks: FloatArray) {
    if (peaks.isEmpty()) return
    val mid = size.height / 2f
    val bw = size.width / peaks.size
    for (i in peaks.indices) {
        val h = peaks[i] * mid
        drawRect(
            Color(0xFF3DD6FF),
            topLeft = Offset(i * bw, mid - h),
            size = androidx.compose.ui.geometry.Size(bw.coerceAtLeast(1f), h * 2f)
        )
    }
}

private fun DrawScope.drawHandle(x: Float, color: Color) {
    drawRect(color, topLeft = Offset(x - 2f, 0f),
        size = androidx.compose.ui.geometry.Size(4f, size.height))
}
