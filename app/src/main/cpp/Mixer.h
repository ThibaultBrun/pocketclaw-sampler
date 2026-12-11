#pragma once
#include "Voice.h"
#include "Sample.h"
#include <array>
#include <mutex>
#include <unordered_map>

namespace pc {

// Realtime-safe-ish polyphonic mixer. Control thread posts commands under a
// lock; the audio thread only reads voice state and renders. For a pro build
// this is where a lock-free command FIFO would go; kept simple + correct here.
class Mixer {
public:
    static constexpr int kMaxVoices = 64;

    void setEngineRate(int rate) { engineRate_ = rate; }

    // Register/replace a sample by id (pad index or keyboard = -1 reserved).
    void putSample(int id, SamplePtr s);

    // Trigger a pad (one-shot or hold) with its parameters.
    void triggerPad(int padIndex, int chokeGroup, bool oneShot,
                    float volume, float pan, int pitchSemitones,
                    float trimStart, float trimEnd);

    // Trigger a chromatic keyboard note.
    void triggerKey(int midiNote, int rootNote, float volume,
                    float attackMs, float decayMs, float sustain, float releaseMs);

    // Trigger a keyboard note with pitch preserved-length (time-stretch), so the
    // tonality changes but the note duration stays the same. Buffers are cached
    // per (note-root) offset.
    void triggerKeyStretched(int midiNote, int rootNote, float volume,
                             float attackMs, float decayMs, float sustain, float releaseMs);
    void clearStretchCache();

    void noteOff(int noteId);     // release voices matching this logical note id
    void allNotesOff();

    // Audio-thread entry: fill `out` with `frames` stereo frames.
    void render(float* out, int frames);

    // --- master capture (bounce the live mix to disk) ---
    void startCapture();
    // Stops capture and returns the captured interleaved stereo frames.
    std::vector<float> stopCapture();
    bool isCapturing() const { return capturing_; }

private:
    Voice* allocVoice();
    void chokeGroup(int group, int exceptNoteId);

    std::array<Voice, kMaxVoices> voices_;
    std::unordered_map<int, SamplePtr> samples_;   // id -> sample
    std::mutex lock_;
    int engineRate_ = 48000;

    std::atomic<bool> capturing_{false};
    std::vector<float> capture_;   // interleaved stereo, guarded by lock_

    // cache of time-stretched keyboard buffers keyed by semitone offset
    std::unordered_map<int, SamplePtr> stretchCache_;

    static constexpr int kKeyboardSampleId = -1;
    // logical note id space: pads 0..7 use 1000+index, keys use midiNote
};

} // namespace pc
