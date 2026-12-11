#pragma once
#include "Sample.h"

namespace pc {

// WSOLA-based time-stretch: returns a new Sample whose duration is scaled by
// `stretch` (e.g. 2.0 = twice as long) while preserving pitch. Combined with a
// resample at `pitchRatio`, this lets a note change pitch WITHOUT changing the
// playback duration ("change tonality, keep length", like Audacity).
//
// To change pitch but keep length: play the sample at pitchRatio (which shortens
// it by 1/pitchRatio), then time-stretch by pitchRatio to restore the length.
SamplePtr pitchShiftPreserveLength(const SamplePtr& in, int engineRate, double pitchRatio);

} // namespace pc
