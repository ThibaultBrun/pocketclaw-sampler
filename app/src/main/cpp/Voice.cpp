#include "Voice.h"
#include <algorithm>

namespace pc {

void Voice::start(const SamplePtr& s, int engineRate, double pitchRatio,
                  float volume, float pan, int noteId, int chokeGroup,
                  bool oneShot, float trimStart, float trimEnd,
                  float attackMs, float decayMs, float sustain, float releaseMs) {
    sample_ = s;
    engineRate_ = engineRate;
    // compensate for sample-rate mismatch in the resample ratio
    ratio_ = pitchRatio * ((double)s->sampleRate / (double)engineRate);
    noteId_ = noteId;
    chokeGroup_ = chokeGroup;
    hold_ = !oneShot;

    const int fc = s->frameCount();
    startFrame_ = (int)(std::clamp(trimStart, 0.f, 1.f) * fc);
    endFrame_ = std::max(startFrame_ + 1,
                         (int)(std::clamp(trimEnd, 0.f, 1.f) * fc));
    pos_ = (double)startFrame_;

    const float p = (std::clamp(pan, -1.f, 1.f) + 1.f) * 0.5f;
    gainL_ = volume * (1.f - p);
    gainR_ = volume * p;

    attackFrames_ = std::max(1, (int)(attackMs / 1000.f * engineRate_));
    decayFrames_ = std::max(0, (int)(decayMs / 1000.f * engineRate_));
    sustainLevel_ = std::clamp(sustain, 0.f, 1.f);
    releaseFrames_ = std::max(1, (int)(releaseMs / 1000.f * engineRate_));

    env_ = 0.f;
    stage_ = EnvStage::Attack;
    active_ = true;
}

void Voice::noteOff() {
    if (!active_) return;
    if (stage_ != EnvStage::Release && stage_ != EnvStage::Done)
        stage_ = EnvStage::Release;
}

void Voice::choke() {
    if (!active_) return;
    releaseFrames_ = std::max(1, (int)(0.004f * engineRate_)); // ~4ms, click-free
    stage_ = EnvStage::Release;
}

float Voice::advanceEnv() {
    switch (stage_) {
        case EnvStage::Attack:
            env_ += 1.f / attackFrames_;
            if (env_ >= 1.f) { env_ = 1.f; stage_ = decayFrames_ > 0 ? EnvStage::Decay : EnvStage::Sustain; }
            break;
        case EnvStage::Decay:
            env_ -= (1.f - sustainLevel_) / decayFrames_;
            if (env_ <= sustainLevel_) { env_ = sustainLevel_; stage_ = EnvStage::Sustain; }
            break;
        case EnvStage::Sustain:
            break;
        case EnvStage::Release:
            env_ -= 1.f / releaseFrames_;
            if (env_ <= 0.f) { env_ = 0.f; stage_ = EnvStage::Done; }
            break;
        case EnvStage::Done:
            break;
    }
    return env_;
}

void Voice::render(float* out, int frames) {
    if (!sample_) { active_ = false; return; }
    for (int f = 0; f < frames; ++f) {
        if (stage_ == EnvStage::Done || pos_ >= endFrame_) { active_ = false; return; }
        const float e = advanceEnv();
        out[f * 2]     += sample_->at(pos_, 0) * gainL_ * e;
        out[f * 2 + 1] += sample_->at(pos_, 1) * gainR_ * e;
        pos_ += ratio_;
    }
}

} // namespace pc
