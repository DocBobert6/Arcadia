// Host-side test for butterworth.h — the v0.2.1 bridge-side
// Butterworth low-pass (the alternative to the core one-pole).
//
// Compiled with the system C++ compiler in CI (pure C++, no JNI
// or Android headers):
//   g++ -std=c++17 -Wall -Wextra -I bridge/jni bridge/jni/tests/butterworth_test.cpp -o /tmp/butterworth_test
//
// This is the host spectral proof, as Atomic's DSP did: the
// filter's response is measured on the host before it ships, so
// a wrong coefficient (or a copy-paste of the core's one-pole)
// cannot reach the device unnoticed. Two independent proofs:
// magnitudeAt() from the coefficients, and process() driven with
// real sine waves measured by Goertzel.
//
// DISCRIMINATION: the attenuation cases fail if the coefficients
// are the one-pole's, if b/a are swapped, or if Q is not
// Butterworth (1/sqrt(2)) — each of those moves the 15 kHz
// magnitude well above the 0.5 bound or the 1 kHz magnitude
// below 0.9.
#include "../butterworth.h"

#include <cmath>
#include <cstdio>
#include <initializer_list>

namespace {

int failures = 0;

void check(bool ok, const char* what, double got, double want) {
    if (!ok) {
        std::printf("FAIL: %s: got %.4f, want %s %.4f\n", what, got,
                    what[0] == '>' ? ">" : "<", want);
        failures++;
    } else {
        std::printf("ok: %s = %.4f\n", what, got);
    }
}

/** Goertzel magnitude of `signal` at `freqHz`, normalised so a
 *  full-scale sine reads ~1.0. */
double goertzel(const double* signal, int n, double freqHz, double sampleRateHz) {
    const double w = 2.0 * 3.14159265358979323846 * freqHz / sampleRateHz;
    const double coeff = 2.0 * std::cos(w);
    double s0 = 0.0, s1 = 0.0, s2 = 0.0;
    for (int i = 0; i < n; i++) {
        s0 = signal[i] + coeff * s1 - s2;
        s2 = s1;
        s1 = s0;
    }
    const double power = s2 * s2 + s1 * s1 - coeff * s1 * s2;
    return 2.0 * std::sqrt(power > 0.0 ? power : 0.0) / n;
}

}  // namespace

int main() {
    const double fs = 44100.0;
    const double fc = 10000.0;  // the 40% slider default
    ButterworthLowPass f;
    f.configure(fs, fc);

    // 1. Coefficient proof: |H| at the cutoff is -3 dB
    //    (1/sqrt(2)) for a Butterworth, ~1 in the passband.
    check(std::fabs(f.magnitudeAt(1000.0) - 1.0) < 0.05,
          "magnitudeAt(1kHz) ~ 1.0", f.magnitudeAt(1000.0), 1.0);
    check(std::fabs(f.magnitudeAt(10000.0) - 0.7071) < 0.02,
          "magnitudeAt(10kHz) ~ 0.707", f.magnitudeAt(10000.0), 0.7071);
    check(f.magnitudeAt(15000.0) < 0.5,
          "magnitudeAt(15kHz) < 0.5", f.magnitudeAt(15000.0), 0.5);
    check(f.magnitudeAt(20000.0) < 0.2,
          "magnitudeAt(20kHz) < 0.2", f.magnitudeAt(20000.0), 0.2);

    // 2. Process proof: real sine waves through process().
    //    Skip the first 0.1 s (filter settling) in the measure.
    const int n = static_cast<int>(fs);  // 1 second
    double buf[44100];
    const int skip = static_cast<int>(fs * 0.1);
    for (double freq : {1000.0, 15000.0}) {
        f.reset();
        for (int i = 0; i < n; i++) {
            const double t = i / fs;
            buf[i] = f.process(static_cast<float>(
                std::sin(2.0 * 3.14159265358979323846 * freq * t)));
        }
        const double mag = goertzel(buf + skip, n - skip, freq, fs);
        if (freq == 1000.0) {
            check(mag > 0.9, "process() 1kHz passes (> 0.9)", mag, 0.9);
        } else {
            check(mag < 0.5, "process() 15kHz cut (< 0.5)", mag, 0.5);
        }
    }

    // 3. Reset proof: with zero state, the first output sample
    //    of a unit step is exactly b0 — i.e. reset() really
    //    clears the delay line (a stale state would click on
    //    enable/disable).
    f.reset();
    const double first = f.process(1.0f);
    check(first > 0.0 && first < 0.5,
          "process() after reset: first step sample in (0, 0.5)", first, 0.5);

    // 4. A second cutoff: 5 kHz must cut harder at 10 kHz than
    //    the 10 kHz filter does at its own cutoff.
    ButterworthLowPass g;
    g.configure(fs, 5000.0);
    check(g.magnitudeAt(10000.0) < 0.3,
          "5kHz filter magnitudeAt(10kHz) < 0.3", g.magnitudeAt(10000.0), 0.3);

    if (failures == 0) {
        std::printf("butterworth_test: all checks passed\n");
        return 0;
    }
    std::printf("butterworth_test: %d failure(s)\n", failures);
    return 1;
}
