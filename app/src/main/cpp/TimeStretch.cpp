#include "TimeStretch.h"
#include <vector>
#include <cmath>
#include <algorithm>

namespace pc {

namespace {

// Resample a mono channel by `ratio` (ratio>1 => shorter/higher) with linear
// interpolation. Returns resampled mono buffer.
std::vector<float> resampleMono(const std::vector<float>& in, double ratio) {
    const int n = (int)in.size();
    if (n == 0) return {};
    const int outN = std::max(1, (int)(n / ratio));
    std::vector<float> out(outN);
    for (int i = 0; i < outN; ++i) {
        double pos = i * ratio;
        int p = (int)pos;
        double frac = pos - p;
        float a = in[std::min(p, n - 1)];
        float b = in[std::min(p + 1, n - 1)];
        out[i] = (float)(a + (b - a) * frac);
    }
    return out;
}

// WSOLA time-stretch of a mono buffer by `stretch` (output length = in*stretch),
// preserving pitch. Uses overlap-add with cross-correlation search to align
// grains for minimal phase discontinuity.
std::vector<float> wsolaMono(const std::vector<float>& in, double stretch, int rate) {
    const int n = (int)in.size();
    if (n == 0 || stretch <= 0.0) return in;

    const int frame = std::max(256, rate / 40);   // ~25 ms grain
    const int half = frame / 2;                    // hop out = half (50% OA)
    const int seek = frame / 8;                    // search window for alignment
    const int hopOut = half;
    const int hopIn = (int)(hopOut / stretch);

    const int outLen = std::max(frame, (int)(n * stretch) + frame);
    std::vector<float> out(outLen, 0.f);
    std::vector<float> win(frame);
    for (int i = 0; i < frame; ++i)                 // Hann window
        win[i] = 0.5f * (1.f - std::cos(2.f * (float)M_PI * i / (frame - 1)));

    int inPos = 0;
    int outPos = 0;
    int lastInPos = 0;
    while (outPos + frame < outLen && inPos + frame < n) {
        // find best-aligned grain near inPos using cross-correlation vs the
        // overlap region already written in `out`
        int bestOff = 0;
        if (outPos >= half) {
            float best = -1e30f;
            for (int off = -seek; off <= seek; ++off) {
                int ip = inPos + off;
                if (ip < 0 || ip + half >= n) continue;
                float corr = 0.f;
                for (int k = 0; k < half; k += 4)   // sparse corr for speed
                    corr += in[ip + k] * out[outPos - half + k];
                if (corr > best) { best = corr; bestOff = off; }
            }
        }
        int ip = std::clamp(inPos + bestOff, 0, n - frame);
        for (int k = 0; k < frame; ++k)
            out[outPos + k] += in[ip + k] * win[k];

        outPos += hopOut;
        lastInPos = ip;
        inPos += hopIn;
        (void)lastInPos;
    }
    out.resize(std::max(1, (int)(n * stretch)));
    return out;
}

} // namespace

SamplePtr pitchShiftPreserveLength(const SamplePtr& in, int /*engineRate*/, double pitchRatio) {
    if (!in || pitchRatio <= 0.0) return in;
    const int ch = in->channels;
    const int fc = in->frameCount();
    if (fc <= 0) return in;

    auto out = std::make_shared<Sample>();
    out->channels = ch;
    out->sampleRate = in->sampleRate;

    // de-interleave, process each channel, re-interleave
    std::vector<std::vector<float>> chans(ch, std::vector<float>(fc));
    for (int f = 0; f < fc; ++f)
        for (int c = 0; c < ch; ++c)
            chans[c][f] = in->data[f * ch + c];

    std::vector<std::vector<float>> done(ch);
    int outFrames = fc;
    for (int c = 0; c < ch; ++c) {
        // 1) resample up/down for pitch (changes length by 1/ratio)
        auto r = resampleMono(chans[c], pitchRatio);
        // 2) time-stretch back to original length (stretch = ratio)
        auto s = wsolaMono(r, pitchRatio, in->sampleRate);
        done[c] = std::move(s);
        outFrames = (int)done[c].size();
    }
    // align channel lengths
    for (auto& d : done) d.resize(outFrames, 0.f);

    out->data.resize((size_t)outFrames * ch);
    for (int f = 0; f < outFrames; ++f)
        for (int c = 0; c < ch; ++c)
            out->data[f * ch + c] = done[c][f];
    return out;
}

} // namespace pc
