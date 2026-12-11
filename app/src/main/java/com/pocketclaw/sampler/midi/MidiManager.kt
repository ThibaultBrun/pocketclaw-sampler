package com.pocketclaw.sampler.midi

import android.content.Context
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager as AndroidMidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Handler
import android.os.Looper
import android.util.Log

/** Parsed MIDI event handed to the app layer. */
sealed class MidiEvent {
    data class NoteOn(val channel: Int, val note: Int, val velocity: Int) : MidiEvent()
    data class NoteOff(val channel: Int, val note: Int) : MidiEvent()
    data class ControlChange(val channel: Int, val cc: Int, val value: Int) : MidiEvent()
}

/**
 * Detects a USB MIDI controller (e.g. Akai MPK Mini), opens its output port and
 * streams parsed [MidiEvent]s on the main thread via [onEvent].
 */
class MidiManager(context: Context) {

    private val appContext = context.applicationContext
    private val manager =
        appContext.getSystemService(Context.MIDI_SERVICE) as? AndroidMidiManager

    private var outputPort: MidiOutputPort? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    var onEvent: ((MidiEvent) -> Unit)? = null
    var onDeviceName: ((String?) -> Unit)? = null

    private val deviceCallback = object : AndroidMidiManager.DeviceCallback() {
        override fun onDeviceAdded(device: MidiDeviceInfo) { openFirstInput() }
        override fun onDeviceRemoved(device: MidiDeviceInfo) {
            closePort(); mainHandler.post { onDeviceName?.invoke(null) }
        }
    }

    fun open() {
        val m = manager ?: run { Log.w(TAG, "No MIDI service"); return }
        m.registerDeviceCallback(deviceCallback, mainHandler)
        openFirstInput()
    }

    fun close() {
        manager?.unregisterDeviceCallback(deviceCallback)
        closePort()
    }

    private fun openFirstInput() {
        val m = manager ?: return
        val devices = m.devices
        // prefer a device that actually has output ports (sends MIDI to us)
        val info = devices.firstOrNull { it.outputPortCount > 0 } ?: return
        val name = info.properties.getString(MidiDeviceInfo.PROPERTY_NAME)
            ?: info.properties.getString(MidiDeviceInfo.PROPERTY_PRODUCT)
        m.openDevice(info, { device ->
            if (device == null) return@openDevice
            closePort()
            val port = device.openOutputPort(0) ?: return@openDevice
            port.connect(parser)
            outputPort = port
            mainHandler.post { onDeviceName?.invoke(name) }
            Log.i(TAG, "Opened MIDI device: $name")
        }, mainHandler)
    }

    private fun closePort() {
        try { outputPort?.close() } catch (_: Exception) {}
        outputPort = null
    }

    /** Running-status aware MIDI byte parser. */
    private val parser = object : MidiReceiver() {
        private var status = 0
        private var d1 = -1

        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
            var i = offset
            val end = offset + count
            while (i < end) {
                val b = msg[i].toInt() and 0xFF
                if (b >= 0x80) {
                    if (b >= 0xF8) { i++; continue } // realtime, ignore
                    status = b; d1 = -1
                } else {
                    if (d1 < 0) d1 = b
                    else { dispatch(status, d1, b); d1 = -1 }
                }
                i++
            }
        }

        private fun dispatch(status: Int, data1: Int, data2: Int) {
            val type = status and 0xF0
            val ch = status and 0x0F
            val ev = when (type) {
                0x90 -> if (data2 == 0) MidiEvent.NoteOff(ch, data1)
                        else MidiEvent.NoteOn(ch, data1, data2)
                0x80 -> MidiEvent.NoteOff(ch, data1)
                0xB0 -> MidiEvent.ControlChange(ch, data1, data2)
                else -> null
            } ?: return
            mainHandler.post { onEvent?.invoke(ev) }
        }
    }

    companion object { private const val TAG = "MidiManager" }
}
