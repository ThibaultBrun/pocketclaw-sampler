# PocketClaw Sampler 🎛️

A free, open-source **Android sampling & recording studio** that turns your phone
+ a USB-C MIDI controller (e.g. **Akai MPK Mini MK3 / IV**) into a nomad beat
machine — think *Koala Sampler* meets *GarageBand*.

Built for **pro low-latency** audio: the engine runs on **Google Oboe (C++/NDK)**
targeting the AAudio MMAP fast path (< 15 ms round-trip on capable devices).

---

## ✨ Features

- **Mic sampling** — record any sound to a pad/track (WAV 44.1 kHz / 16-bit),
  with trim (start/end) handles. Import local `.wav` / `.mp3` too.
- **8 drum pads** — synced to the Akai's physical pads, each with its own sample,
  volume, pan, pitch (−12…+12 st), One-Shot / Hold, and **choke groups**
  (closed hat cuts open hat).
- **Chromatic keyboard** — spread any sample across the keys with real-time
  pitch-shifting `ratio = 2^((note − root)/12)` and an **ADSR** envelope
  (attack/release) to kill clicks.
- **Sequencer / looper** — Play / Stop / Record, metronome, BPM 60–200,
  multi-pass loop recording with 1/16 quantize. Export the mix to WAV.
- **Projects & MIDI Learn** — save/load self-contained kits (JSON + WAV folder);
  long-press a pad, hit a key on the Akai → it's bound.

---

## 🧱 Architecture

```
app/src/main/
├── cpp/                     # Native Oboe engine (C++17)
│   ├── AudioEngine.*        # Oboe low-latency output stream
│   ├── Mixer.*              # 64-voice polyphonic mixer + choke groups
│   ├── Voice.*              # pitch (resample) + ADSR per voice
│   ├── Sample.h             # in-memory interpolated sample
│   ├── WavIo.*              # WAV read/write
│   └── native_bridge.cpp    # JNI surface
└── java/com/pocketclaw/sampler/
    ├── audio/NativeAudio.kt # JNI bridge (Kotlin side)
    ├── audio/MicRecorder.kt # AudioRecord → WAV
    ├── audio/Sequencer.kt   # loop recorder / transport
    ├── midi/MidiManager.kt  # USB MIDI detect + parse (Note/CC)
    ├── data/ProjectStore.kt # kit persistence
    ├── model/Models.kt      # Pad / Keyboard / Project
    ├── ui/*                 # Jetpack Compose studio UI
    └── MainActivity.kt
```

---

## 🔧 Build (headless, no Android Studio)

Requires: JDK 17+, Android SDK (platform 34, build-tools 34), **NDK r26**, CMake 3.22.

```bash
# point the build at your SDK
export ANDROID_HOME=/path/to/Android/Sdk          # Windows: C:\Android\Sdk
echo "sdk.dir=$ANDROID_HOME" > local.properties

# build a debug APK
./gradlew assembleDebug          # Windows: .\gradlew.bat assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk
```

### Install on the phone via ADB

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## 🎹 Akai MPK Mini setup

- Plug the Akai into the phone with a **USB-C OTG** cable (or USB-C-to-USB-C).
  Android must support **USB host** mode (most phones from 2018+).
- **Pads**: factory default sends notes on **MIDI ch 10**, notes 36–43.
  Use **MIDI Learn** (long-press a pad → hit the Akai pad) to remap.
- **Keyboard**: notes on **ch 1** drive the chromatic instrument.
- Knobs send **CC** (wired into the engine, UI mapping coming next).

Recommended: set the Akai to a program where pads = Note mode (not Program
Change) so hits register as Note On.

---

## 🗺️ Roadmap

- [x] Waveform editor UI with draggable trim handles
- [x] Per-pad knob→parameter CC mapping from MIDI Learn
- [x] mp3/aac import via MediaCodec → float sample bridge
- [x] Multi-track loop lanes + per-track mute/solo
- [x] WAV stereo mixdown export to `Music/`

### Next ideas
- [ ] Per-pad full param editor (vol/pan/pitch/choke) sheet
- [ ] Swing / groove templates
- [ ] FX send (reverb/delay) bus

---

## 📄 License

MIT. Free and open-source, no paid dependencies.
