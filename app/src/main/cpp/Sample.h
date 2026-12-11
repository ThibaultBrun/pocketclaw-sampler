#pragma once
#include <vector>
#include <cstdint>
#include <memory>

namespace pc {

// Decoded audio held in memory, always stored as interleaved float frames.
struct Sample {
    std::vector<float> data;   // interleaved
    int channels = 1;
    int sampleRate = 48000;

    int frameCount() const { return channels ? (int)(data.size() / channels) : 0; }

    // Linear-interpolated read of channel `ch` at fractional frame `pos`.
    inline float at(double pos, int ch) const {
        if (pos < 0.0) return 0.f;
        const int i = (int)pos;
        const int fc = frameCount();
        const int c = ch < channels ? ch : channels - 1;
        if (i + 1 >= fc) {
            const int idx = i * channels + c;
            return idx >= 0 && idx < (int)data.size() ? data[idx] : 0.f;
        }
        const float frac = (float)(pos - i);
        const float a = data[i * channels + c];
        const float b = data[(i + 1) * channels + c];
        return a + (b - a) * frac;
    }
};

using SamplePtr = std::shared_ptr<Sample>;

} // namespace pc
