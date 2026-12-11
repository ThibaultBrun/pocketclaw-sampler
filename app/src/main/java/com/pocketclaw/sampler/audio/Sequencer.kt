package com.pocketclaw.sampler.audio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** A recorded performance event (pad hit or key note), timestamped in ms. */
data class SeqEvent(val timeMs: Long, val action: () -> Unit)

/**
 * Loop recorder + transport. Records live triggers against a bar grid, then
 * loops them in time. Quantization snaps events to the nearest 1/16 step.
 */
class Sequencer(private val scope: CoroutineScope) {

    var bpm: Int = 120
    var bars: Int = 4
    var quantize: Boolean = true
    var metronomeOn: Boolean = true

    var onBeat: ((beat: Int) -> Unit)? = null
    var onMetronome: ((accent: Boolean) -> Unit)? = null

    private val events = mutableListOf<SeqEvent>()
    private var recording = false
    private var playJob: Job? = null
    private var loopStartMs = 0L

    val isPlaying get() = playJob?.isActive == true
    val isRecording get() = recording

    private fun stepMs(): Double = 60_000.0 / bpm / 4.0          // 1/16 note
    private fun loopLenMs(): Long = (60_000.0 / bpm * 4 * bars).toLong()

    fun startRecording() {
        events.clear()
        recording = true
        loopStartMs = System.currentTimeMillis()
    }

    fun record(action: () -> Unit) {
        if (!recording) return
        var t = System.currentTimeMillis() - loopStartMs
        if (quantize) {
            val step = stepMs()
            t = (Math.round(t / step) * step).toLong()
        }
        events.add(SeqEvent(t % loopLenMs(), action))
    }

    fun stopRecording() { recording = false }

    fun play() {
        stop()
        playJob = scope.launch {
            val len = loopLenMs()
            val beatMs = 60_000L / bpm
            while (isActive) {
                val start = System.currentTimeMillis()
                // schedule a full loop pass
                val sorted = events.sortedBy { it.timeMs }
                var idx = 0
                var beat = 0
                var nextBeat = 0L
                while (isActive) {
                    val now = System.currentTimeMillis() - start
                    if (now >= len) break
                    if (now >= nextBeat) {
                        onBeat?.invoke(beat % (bars * 4))
                        if (metronomeOn) onMetronome?.invoke(beat % 4 == 0)
                        beat++; nextBeat += beatMs
                    }
                    while (idx < sorted.size && sorted[idx].timeMs <= now) {
                        sorted[idx].action(); idx++
                    }
                    delay(2)
                }
            }
        }
    }

    fun stop() {
        playJob?.let { if (it.isActive) it.cancel() }
        playJob = null
    }
}
