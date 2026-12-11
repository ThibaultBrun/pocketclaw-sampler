#pragma once
#include "Mixer.h"
#include <oboe/Oboe.h>
#include <atomic>
#include <memory>

namespace pc {

// Oboe low-latency output stream driving the Mixer. Requests the fastest
// shared/exclusive path the device offers (AAudio MMAP when available).
class AudioEngine : public oboe::AudioStreamDataCallback {
public:
    bool start();
    void stop();

    Mixer& mixer() { return mixer_; }
    int sampleRate() const { return sampleRate_; }

    oboe::DataCallbackResult onAudioReady(
            oboe::AudioStream* stream, void* audioData, int32_t numFrames) override;

private:
    std::shared_ptr<oboe::AudioStream> stream_;
    Mixer mixer_;
    int sampleRate_ = 48000;
    std::atomic<bool> running_{false};
};

} // namespace pc
