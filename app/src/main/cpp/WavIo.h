#pragma once
#include "Sample.h"
#include <string>

namespace pc {

// Minimal WAV reader/writer (PCM 16-bit and float), loads into float frames.
// For mp3/other formats the Kotlin layer decodes via MediaCodec and hands us
// raw float frames instead.
SamplePtr loadWav(const std::string& path);
bool writeWav16(const std::string& path, const float* interleaved,
                int frames, int channels, int sampleRate);

} // namespace pc
