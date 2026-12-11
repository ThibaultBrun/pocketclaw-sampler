package com.pocketclaw.sampler.audio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** A recorded performance event (pad hit or key note), timestamped in ms. */
data class SeqEvent(val timeMs: Long, val action: () -> Unit)

/** One loop lane: an independent overdub layer with mute/solo. */
class Track(val id: Int) {
    val events = mutableListOf<SeqEvent>()
    var muted = false
    var solo = false
    var name = "Track ${id + 1}"
}

/**
 * Multi-track loop recorder + transport. Each new recording pass creates/overdubs
 * a lane. Lanes support mute/solo. Quantization snaps events to the nearest 1/16.
 */
class Sequencer(private val scope: CoroutineScope) {

    var bpm: Int = 120
    var bars: Int = 4
    var quantize: Boolean = true
    var metronomeOn: Boolean = true

    var onBeat: ((beat: Int) -> Unit)? = null
    var onMetronome: ((accent: Boolean) -> Unit)? = null

    val tracks = mutableListOf<Track>()
    private var activeTrack: Track? = null
    private var recording = false
    private var playJob: Job? = null
    private var loopStartMs = 0L
    private var nextTrackId = 0

    val isPlaying get() = playJob?.isActive == true
    val isRecording get() = recording

    private fun stepMs(): Double = 60_000.0 / bpm / 4.0
    private fun loopLenMs(): Long = (60_000.0 / bpm * 4 * bars).toLong()

    fun startRecording() {
        val t = Track(nextTrackId++)
        tracks.add(t)
        activeTrack = t
        recording = true
        loopStartMs = System.currentTimeMillis()
    }

    fun record(action: () -> Unit) {
        if (!recording) return
        val t = activeTrack ?: return
        var tm = System.currentTimeMillis() - loopStartMs
        if (quantize) {
            val step = stepMs()
            tm = (Math.round(tm / step) * step).toLong()
        }
        t.events.add(SeqEvent(tm % loopLenMs(), action))
    }

    fun stopRecording() { recording = false; activeTrack = null }

    fun setMuted(id: Int, muted: Boolean) { tracks.firstOrNull { it.id == id }?.muted = muted }
    fun setSolo(id: Int, solo: Boolean) { tracks.firstOrNull { it.id == id }?.solo = solo }
    fun clearTrack(id: Int) { tracks.removeAll { it.id == id } }
    fun clearAll() { tracks.clear() }

    private fun audibleTracks(): List<Track> {
        val soloed = tracks.filter { it.solo }
        val pool = if (soloed.isNotEmpty()) soloed else tracks
        return pool.filter { !it.muted }
    }

    fun play() {
        stop()
        playJob = scope.launch {
            val len = loopLenMs()
            val beatMs = 60_000L / bpm
            while (isActive) {
                val start = System.currentTimeMillis()
                // merge audible lanes into one sorted timeline for this pass
                val merged = audibleTracks().flatMap { it.events }.sortedBy { it.timeMs }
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
                    while (idx < merged.size && merged[idx].timeMs <= now) {
                        merged[idx].action(); idx++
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
