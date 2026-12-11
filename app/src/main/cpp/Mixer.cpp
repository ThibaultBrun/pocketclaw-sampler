#include "Mixer.h"
#include "TimeStretch.h"
#include <cstring>

namespace pc {

void Mixer::putSample(int id, SamplePtr s) {
    std::lock_guard<std::mutex> g(lock_);
    samples_[id] = std::move(s);
}

Voice* Mixer::allocVoice() {
    for (auto& v : voices_) if (!v.active()) return &v;
    return &voices_[0]; // steal voice 0 if fully saturated
}

void Mixer::chokeGroup(int group, int exceptNoteId) {
    if (group == 0) return;
    for (auto& v : voices_) {
        if (v.active() && v.chokeGroup() == group && v.noteId() != exceptNoteId)
            v.choke();
    }
}

void Mixer::triggerPad(int padIndex, int chokeGrp, bool oneShot,
                       float volume, float pan, int pitchSemitones,
                       float trimStart, float trimEnd) {
    std::lock_guard<std::mutex> g(lock_);
    auto it = samples_.find(padIndex);
    if (it == samples_.end() || !it->second) return;
    const int noteId = 1000 + padIndex;
    chokeGroup(chokeGrp, noteId);
    Voice* v = allocVoice();
    v->start(it->second, engineRate_, Voice::ratioFromSemitones(pitchSemitones),
             volume, pan, noteId, chokeGrp, oneShot, trimStart, trimEnd,
             1.f, 0.f, 1.f, 8.f); // pads: fast attack, short release
}

void Mixer::triggerKey(int midiNote, int rootNote, float volume,
                       float attackMs, float decayMs, float sustain, float releaseMs) {
    std::lock_guard<std::mutex> g(lock_);
    auto it = samples_.find(kKeyboardSampleId);
    if (it == samples_.end() || !it->second) return;
    Voice* v = allocVoice();
    v->start(it->second, engineRate_, Voice::ratioFromNote(midiNote, rootNote),
             volume, 0.f, midiNote, 0, /*oneShot=*/false,
             0.f, 1.f, attackMs, decayMs, sustain, releaseMs);
}

void Mixer::triggerKeyStretched(int midiNote, int rootNote, float volume,
                                float attackMs, float decayMs, float sustain, float releaseMs) {
    std::lock_guard<std::mutex> g(lock_);
    auto it = samples_.find(kKeyboardSampleId);
    if (it == samples_.end() || !it->second) return;
    const int semis = midiNote - rootNote;
    SamplePtr buf;
    if (semis == 0) {
        buf = it->second;                       // no shift needed
    } else {
        auto c = stretchCache_.find(semis);
        if (c != stretchCache_.end()) buf = c->second;
        else {
            double ratio = Voice::ratioFromNote(midiNote, rootNote);
            buf = pitchShiftPreserveLength(it->second, engineRate_, ratio);
            stretchCache_[semis] = buf;
        }
    }
    if (!buf) return;
    Voice* v = allocVoice();
    // play the pre-shifted buffer at native pitch (ratio handled inside start)
    v->start(buf, engineRate_, 1.0, volume, 0.f, midiNote, 0, /*oneShot=*/false,
             0.f, 1.f, attackMs, decayMs, sustain, releaseMs);
}

void Mixer::clearStretchCache() {
    std::lock_guard<std::mutex> g(lock_);
    stretchCache_.clear();
}

void Mixer::noteOff(int noteId) {
    std::lock_guard<std::mutex> g(lock_);
    for (auto& v : voices_)
        if (v.active() && v.noteId() == noteId) v.noteOff();
}

void Mixer::allNotesOff() {
    std::lock_guard<std::mutex> g(lock_);
    for (auto& v : voices_) if (v.active()) v.noteOff();
}

void Mixer::render(float* out, int frames) {
    std::memset(out, 0, sizeof(float) * frames * 2);
    std::lock_guard<std::mutex> g(lock_);
    for (auto& v : voices_)
        if (v.active()) v.render(out, frames);
    // soft clip to avoid harsh digital overs when many voices stack
    const int n = frames * 2;
    for (int i = 0; i < n; ++i) {
        float x = out[i];
        if (x > 1.f) x = 1.f; else if (x < -1.f) x = -1.f;
        out[i] = x;
    }
    if (capturing_) capture_.insert(capture_.end(), out, out + n);
}

void Mixer::startCapture() {
    std::lock_guard<std::mutex> g(lock_);
    capture_.clear();
    capture_.reserve(engineRate_ * 2 * 60); // ~1 min headroom
    capturing_ = true;
}

std::vector<float> Mixer::stopCapture() {
    std::lock_guard<std::mutex> g(lock_);
    capturing_ = false;
    std::vector<float> out;
    out.swap(capture_);
    return out;
}

} // namespace pc
