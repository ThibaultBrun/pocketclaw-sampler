#pragma once
#include "Sample.h"
#include <atomic>
#include <cmath>

namespace pc {

enum class EnvStage { Attack, Decay, Sustain, Release, Done };

// A single polyphonic voice: pitch (resample ratio), gain, pan, ADSR.
class Voice {
public:
    void start(const SamplePtr& s, int engineRate, double pitchRatio,
               float volume, float pan, int noteId, int chokeGroup,
               bool oneShot, float trimStart, float trimEnd,
               float attackMs, float decayMs, float sustain, float releaseMs);

    void noteOff();
    void choke();
    // Render `frames` stereo frames additively into `out` (interleaved L,R).
    void render(float* out, int frames);

    bool active() const { return active_; }
    int noteId() const { return noteId_; }
    int chokeGroup() const { return chokeGroup_; }

    static double ratioFromSemitones(int semis) { return std::pow(2.0, semis / 12.0); }
    static double ratioFromNote(int note, int root) { return std::pow(2.0, (note - root) / 12.0); }

private:
    float advanceEnv();

    SamplePtr sample_;
    double pos_ = 0.0;
    double ratio_ = 1.0;
    float gainL_ = 1.f, gainR_ = 1.f;
    int startFrame_ = 0, endFrame_ = 0;
    int engineRate_ = 48000;

    int attackFrames_ = 1, decayFrames_ = 0, releaseFrames_ = 1;
    float sustainLevel_ = 1.f;
    float env_ = 0.f;
    EnvStage stage_ = EnvStage::Done;
    bool hold_ = false;

    int noteId_ = -1;
    int chokeGroup_ = 0;
    std::atomic<bool> active_{false};
};

} // namespace pc
