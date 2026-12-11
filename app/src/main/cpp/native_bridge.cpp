#include <jni.h>
#include <string>
#include <memory>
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
Java_com_pocketclaw_sampler_audio_NativeAudio_nativeAllNotesOff(JNIEnv*, jobject) {
    if (gEngine) gEngine->mixer().allNotesOff();
}

} // extern "C"
