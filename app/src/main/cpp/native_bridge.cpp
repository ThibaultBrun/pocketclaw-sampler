#include <jni.h>
#include <string>
#include <memory>
#include <vector>
#include <cmath>
#include <cstdint>
#include <algorithm>
#include "AudioEngine.h"
#include "WavIo.h"

using namespace pc;

static std::unique_ptr<AudioEngine> gEngine;

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeStart(JNIEnv*, jobject) {
    if (!gEngine) gEngine = std::make_unique<AudioEngine>();
    return gEngine->start() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeStop(JNIEnv*, jobject) {
    if (gEngine) gEngine->stop();
}

JNIEXPORT jint JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeSampleRate(JNIEnv*, jobject) {
    return gEngine ? gEngine->sampleRate() : 0;
}

// Load a WAV file from disk and register it under `id` (pad index or -1 for kb).
JNIEXPORT jboolean JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeLoadSample(
        JNIEnv* env, jobject, jint id, jstring jpath) {
    if (!gEngine) return JNI_FALSE;
    const char* c = env->GetStringUTFChars(jpath, nullptr);
    std::string path(c);
    env->ReleaseStringUTFChars(jpath, c);
    SamplePtr s = loadWav(path);
    if (!s) return JNI_FALSE;
    gEngine->mixer().putSample(id, s);
    return JNI_TRUE;
}

// Register pre-decoded float frames (used by the Kotlin MediaCodec mp3 path).
JNIEXPORT jboolean JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeLoadFloatSample(
        JNIEnv* env, jobject, jint id, jfloatArray jdata, jint channels, jint rate) {
    if (!gEngine) return JNI_FALSE;
    auto s = std::make_shared<Sample>();
    s->channels = channels; s->sampleRate = rate;
    jsize n = env->GetArrayLength(jdata);
    s->data.resize(n);
    env->GetFloatArrayRegion(jdata, 0, n, s->data.data());
    gEngine->mixer().putSample(id, s);
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeTriggerPad(
        JNIEnv*, jobject, jint padIndex, jint chokeGroup, jboolean oneShot,
        jfloat volume, jfloat pan, jint pitch, jfloat trimStart, jfloat trimEnd) {
    if (!gEngine) return;
    gEngine->mixer().triggerPad(padIndex, chokeGroup, oneShot == JNI_TRUE,
                                volume, pan, pitch, trimStart, trimEnd);
}

JNIEXPORT void JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeTriggerKey(
        JNIEnv*, jobject, jint note, jint root, jfloat volume,
        jfloat attackMs, jfloat decayMs, jfloat sustain, jfloat releaseMs) {
    if (!gEngine) return;
    gEngine->mixer().triggerKey(note, root, volume, attackMs, decayMs, sustain, releaseMs);
}

JNIEXPORT void JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeNoteOff(JNIEnv*, jobject, jint noteId) {
    if (gEngine) gEngine->mixer().noteOff(noteId);
}

JNIEXPORT void JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeTriggerKeyStretched(
        JNIEnv*, jobject, jint note, jint root, jfloat volume,
        jfloat attackMs, jfloat decayMs, jfloat sustain, jfloat releaseMs) {
    if (gEngine)
        gEngine->mixer().triggerKeyStretched(note, root, volume, attackMs, decayMs, sustain, releaseMs);
}

JNIEXPORT void JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeClearStretchCache(JNIEnv*, jobject) {
    if (gEngine) gEngine->mixer().clearStretchCache();
}

JNIEXPORT void JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeAllNotesOff(JNIEnv*, jobject) {
    if (gEngine) gEngine->mixer().allNotesOff();
}

// ---- master capture / mixdown export ----

JNIEXPORT void JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeStartCapture(JNIEnv*, jobject) {
    if (gEngine) gEngine->mixer().startCapture();
}

// Stops capture, writes a stereo 16-bit WAV to `path`. Returns frame count.
JNIEXPORT jint JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeStopCaptureToWav(
        JNIEnv* env, jobject, jstring jpath) {
    if (!gEngine) return 0;
    std::vector<float> buf = gEngine->mixer().stopCapture();
    const int frames = (int)(buf.size() / 2);
    if (frames <= 0) return 0;
    const char* c = env->GetStringUTFChars(jpath, nullptr);
    std::string path(c);
    env->ReleaseStringUTFChars(jpath, c);
    writeWav16(path, buf.data(), frames, 2, gEngine->sampleRate());
    return frames;
}

// ---- waveform peaks for the trim editor ----
// Reads a WAV and returns `buckets` min/max abs-peak values (0..1) as a
// float[] of length `buckets` (downsampled envelope).
JNIEXPORT jfloatArray JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeWaveformPeaks(
        JNIEnv* env, jobject, jstring jpath, jint buckets) {
    jfloatArray result = env->NewFloatArray(buckets);
    const char* c = env->GetStringUTFChars(jpath, nullptr);
    std::string path(c);
    env->ReleaseStringUTFChars(jpath, c);
    SamplePtr s = loadWav(path);
    if (!s || buckets <= 0) return result;
    std::vector<float> peaks(buckets, 0.f);
    const int fc = s->frameCount();
    if (fc <= 0) { env->SetFloatArrayRegion(result, 0, buckets, peaks.data()); return result; }
    for (int b = 0; b < buckets; ++b) {
        const int start = (int)((int64_t)b * fc / buckets);
        const int end = (int)((int64_t)(b + 1) * fc / buckets);
        float mx = 0.f;
        for (int f = start; f < end && f < fc; ++f) {
            for (int ch = 0; ch < s->channels; ++ch) {
                float a = std::fabs(s->data[f * s->channels + ch]);
                if (a > mx) mx = a;
            }
        }
        peaks[b] = mx;
    }
    env->SetFloatArrayRegion(result, 0, buckets, peaks.data());
    return result;
}

// Trim leading/trailing near-silence from a WAV in place. `thresh` is a linear
// amplitude threshold (e.g. 0.02). Returns the new frame count (0 on failure).
JNIEXPORT jint JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeAutoTrimWav(
        JNIEnv* env, jobject, jstring jpath, jfloat thresh) {
    const char* c = env->GetStringUTFChars(jpath, nullptr);
    std::string path(c);
    env->ReleaseStringUTFChars(jpath, c);
    SamplePtr s = loadWav(path);
    if (!s) return 0;
    const int fc = s->frameCount();
    const int ch = s->channels;
    if (fc <= 0) return 0;

    auto frameAbsMax = [&](int f) {
        float m = 0.f;
        for (int k = 0; k < ch; ++k) {
            float a = std::fabs(s->data[f * ch + k]);
            if (a > m) m = a;
        }
        return m;
    };

    int start = 0;
    while (start < fc && frameAbsMax(start) < thresh) ++start;
    int end = fc - 1;
    while (end > start && frameAbsMax(end) < thresh) --end;
    if (start >= end) return 0; // all silence, leave as-is

    // small pre-roll / tail so transients aren't clipped (~5 ms)
    const int pad = (int)(0.005f * s->sampleRate);
    start = std::max(0, start - pad);
    end = std::min(fc - 1, end + pad);

    const int newFrames = end - start + 1;
    std::vector<float> out(newFrames * ch);
    for (int f = 0; f < newFrames; ++f)
        for (int k = 0; k < ch; ++k)
            out[f * ch + k] = s->data[(start + f) * ch + k];

    writeWav16(path, out.data(), newFrames, ch, s->sampleRate);
    return newFrames;
}

// Normalise a WAV to a target loudness so all samples sit at the same level.
// targetRms is a linear RMS target (e.g. 0.2 ~ -14 dBFS). We scale by
// target/currentRms, then clamp the gain so the peak never exceeds 0.98
// (prevents clipping on transient-heavy material).
JNIEXPORT jboolean JNICALL
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeNormalizeWav(
        JNIEnv* env, jobject, jstring jpath, jfloat targetRms) {
    const char* c = env->GetStringUTFChars(jpath, nullptr);
    std::string path(c);
    env->ReleaseStringUTFChars(jpath, c);
    SamplePtr s = loadWav(path);
    if (!s || s->data.empty()) return JNI_FALSE;

    double sumSq = 0.0;
    float peak = 0.f;
    for (float v : s->data) { sumSq += (double)v * v; float a = std::fabs(v); if (a > peak) peak = a; }
    const double rms = std::sqrt(sumSq / s->data.size());
    if (rms < 1e-6 || peak < 1e-6) return JNI_FALSE;   // silence

    float gain = (float)(targetRms / rms);
    // don't let the peak clip
    if (peak * gain > 0.98f) gain = 0.98f / peak;

    for (float& v : s->data) v *= gain;
    writeWav16(path, s->data.data(), s->frameCount(), s->channels, s->sampleRate);
    return JNI_TRUE;
}

} // extern "C"
