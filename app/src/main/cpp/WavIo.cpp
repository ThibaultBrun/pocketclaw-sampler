#include "WavIo.h"
#include <cstdio>
#include <cstring>
#include <cstdint>

namespace pc {

namespace {
struct Chunk { char id[4]; uint32_t size; };
uint16_t rd16(const uint8_t* p) { return p[0] | (p[1] << 8); }
uint32_t rd32(const uint8_t* p) { return p[0] | (p[1] << 8) | (p[2] << 16) | (p[3] << 24); }
}

SamplePtr loadWav(const std::string& path) {
    FILE* f = fopen(path.c_str(), "rb");
    if (!f) return nullptr;
    fseek(f, 0, SEEK_END);
    long len = ftell(f);
    fseek(f, 0, SEEK_SET);
    if (len < 44) { fclose(f); return nullptr; }
    std::vector<uint8_t> buf(len);
    if (fread(buf.data(), 1, len, f) != (size_t)len) { fclose(f); return nullptr; }
    fclose(f);

    if (memcmp(buf.data(), "RIFF", 4) != 0 || memcmp(buf.data() + 8, "WAVE", 4) != 0)
        return nullptr;

    uint16_t fmt = 1, channels = 1, bits = 16;
    uint32_t rate = 48000;
    const uint8_t* data = nullptr;
    uint32_t dataSize = 0;

    size_t pos = 12;
    while (pos + 8 <= (size_t)len) {
        const uint8_t* c = buf.data() + pos;
        uint32_t csz = rd32(c + 4);
        if (memcmp(c, "fmt ", 4) == 0) {
            fmt = rd16(c + 8);
            channels = rd16(c + 10);
            rate = rd32(c + 12);
            bits = rd16(c + 22);
        } else if (memcmp(c, "data", 4) == 0) {
            data = c + 8;
            dataSize = csz;
        }
        pos += 8 + csz + (csz & 1);
    }
    if (!data || channels == 0) return nullptr;

    auto s = std::make_shared<Sample>();
    s->channels = channels;
    s->sampleRate = (int)rate;

    if (fmt == 1 && bits == 16) {
        int n = dataSize / 2;
        s->data.resize(n);
        const int16_t* src = reinterpret_cast<const int16_t*>(data);
        for (int i = 0; i < n; ++i) s->data[i] = src[i] / 32768.f;
    } else if (fmt == 3 && bits == 32) {
        int n = dataSize / 4;
        s->data.resize(n);
        memcpy(s->data.data(), data, dataSize);
    } else if (fmt == 1 && bits == 24) {
        int n = dataSize / 3;
        s->data.resize(n);
        for (int i = 0; i < n; ++i) {
            const uint8_t* p = data + i * 3;
            int32_t v = (p[0] << 8) | (p[1] << 16) | (p[2] << 24);
            s->data[i] = (v >> 8) / 8388608.f;
        }
    } else {
        return nullptr; // unsupported; Kotlin MediaCodec path handles it
    }
    return s;
}

bool writeWav16(const std::string& path, const float* interleaved,
                int frames, int channels, int sampleRate) {
    FILE* f = fopen(path.c_str(), "wb");
    if (!f) return false;
    uint32_t dataBytes = frames * channels * 2;
    uint32_t byteRate = sampleRate * channels * 2;
    auto w32 = [&](uint32_t v){ uint8_t b[4]={(uint8_t)v,(uint8_t)(v>>8),(uint8_t)(v>>16),(uint8_t)(v>>24)}; fwrite(b,1,4,f); };
    auto w16 = [&](uint16_t v){ uint8_t b[2]={(uint8_t)v,(uint8_t)(v>>8)}; fwrite(b,1,2,f); };
    fwrite("RIFF",1,4,f); w32(36 + dataBytes); fwrite("WAVE",1,4,f);
    fwrite("fmt ",1,4,f); w32(16); w16(1); w16(channels); w32(sampleRate);
    w32(byteRate); w16(channels * 2); w16(16);
    fwrite("data",1,4,f); w32(dataBytes);
    int n = frames * channels;
    for (int i = 0; i < n; ++i) {
        float x = interleaved[i];
        if (x > 1.f) x = 1.f; else if (x < -1.f) x = -1.f;
        int16_t s = (int16_t)(x * 32767.f);
        w16((uint16_t)s);
    }
    fclose(f);
    return true;
}

} // namespace pc
