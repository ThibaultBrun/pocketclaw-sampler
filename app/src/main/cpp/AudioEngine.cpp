#include "AudioEngine.h"
#include <android/log.h>

#define LOG_TAG "PCEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace pc {

bool AudioEngine::start() {
    if (running_) return true;

    oboe::AudioStreamBuilder b;
    b.setDirection(oboe::Direction::Output)
     ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
     ->setSharingMode(oboe::SharingMode::Exclusive)
     ->setFormat(oboe::AudioFormat::Float)
     ->setChannelCount(oboe::ChannelCount::Stereo)
     ->setDataCallback(this)
     ->setUsage(oboe::Usage::Media)
     ->setContentType(oboe::ContentType::Music);

    oboe::Result r = b.openStream(stream_);
    if (r != oboe::Result::OK || !stream_) {
        LOGE("openStream failed: %s", oboe::convertToText(r));
        return false;
    }

    sampleRate_ = stream_->getSampleRate();
    mixer_.setEngineRate(sampleRate_);

    // size buffer to 2 bursts for a good latency/underrun tradeoff
    stream_->setBufferSizeInFrames(stream_->getFramesPerBurst() * 2);

    r = stream_->requestStart();
    if (r != oboe::Result::OK) {
        LOGE("requestStart failed: %s", oboe::convertToText(r));
        stream_->close();
        stream_.reset();
        return false;
    }
    running_ = true;
    LOGI("engine started: rate=%d burst=%d", sampleRate_, stream_->getFramesPerBurst());
    return true;
}

void AudioEngine::stop() {
    if (!running_) return;
    running_ = false;
    if (stream_) {
        stream_->requestStop();
        stream_->close();
        stream_.reset();
    }
}

oboe::DataCallbackResult AudioEngine::onAudioReady(
        oboe::AudioStream* /*stream*/, void* audioData, int32_t numFrames) {
    mixer_.render(static_cast<float*>(audioData), numFrames);
    return oboe::DataCallbackResult::Continue;
}

} // namespace pc
