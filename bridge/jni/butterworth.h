// Arcadia — RBJ 2nd-order Butterworth low-pass (Q = 1/sqrt(2)).
// Used by the bridge as the alternative to the core's one-pole
// low-pass: exactly one filter at a time (Atomic's rule), never
// stacked.
//
// Pure C++ — no Android or JNI headers — so the host test
// (bridge/jni/tests/butterworth_test.cpp) includes this file
// directly and proves the response on the host before the filter
// ever ships: passband near 0 dB, 15 kHz well down at a 10 kHz
// cutoff. Coefficients follow the RBJ Audio EQ Cookbook
// (low-pass): w0 = 2*pi*fc/fs, alpha = sin(w0)/(2*Q),
// b0 = (1-cos)/2, b1 = 1-cos, b2 = (1-cos)/2,
// a0 = 1+alpha, a1 = -2*cos, a2 = 1-alpha, all normalised by a0.
#pragma once

#include <cmath>

class ButterworthLowPass {
public:
    ButterworthLowPass() = default;

    void configure(double sampleRateHz, double cutoffHz) {
        sampleRateHz_ = sampleRateHz > 0.0 ? sampleRateHz : 44100.0;
        cutoffHz_ = cutoffHz > 0.0 ? cutoffHz : 10000.0;
        const double q = 1.0 / std::sqrt(2.0);  // Butterworth
        const double w0 = 2.0 * kPi * cutoffHz_ / sampleRateHz_;
        const double cosW0 = std::cos(w0);
        const double alpha = std::sin(w0) / (2.0 * q);
        const double a0 = 1.0 + alpha;
        b0_ = ((1.0 - cosW0) / 2.0) / a0;
        b1_ = (1.0 - cosW0) / a0;
        b2_ = b0_;
        a1_ = (-2.0 * cosW0) / a0;
        a2_ = (1.0 - alpha) / a0;
    }

    void reset() {
        x1_ = x2_ = y1_ = y2_ = 0.0;
    }

    float process(float x) {
        const double in = x;
        const double out = b0_ * in + b1_ * x1_ + b2_ * x2_ - a1_ * y1_ - a2_ * y2_;
        x2_ = x1_;
        x1_ = in;
        y2_ = y1_;
        y1_ = out;
        return static_cast<float>(out);
    }

    /** |H(f)| at a frequency, from the configured coefficients —
     *  the host test's proof, independent of process(). */
    double magnitudeAt(double freqHz) const {
        const double w = 2.0 * kPi * freqHz / sampleRateHz_;
        const double cosW = std::cos(w);
        const double cos2W = std::cos(2.0 * w);
        const double sinW = std::sin(w);
        const double sin2W = std::sin(2.0 * w);
        const double reNum = b0_ + b1_ * cosW + b2_ * cos2W;
        const double imNum = -(b1_ * sinW + b2_ * sin2W);
        const double reDen = 1.0 + a1_ * cosW + a2_ * cos2W;
        const double imDen = -(a1_ * sinW + a2_ * sin2W);
        const double num = std::sqrt(reNum * reNum + imNum * imNum);
        const double den = std::sqrt(reDen * reDen + imDen * imDen);
        return den > 0.0 ? num / den : 0.0;
    }

    double cutoffHz() const { return cutoffHz_; }
    double sampleRateHz() const { return sampleRateHz_; }

private:
    static constexpr double kPi = 3.14159265358979323846;
    double b0_ = 0.0, b1_ = 0.0, b2_ = 0.0, a1_ = 0.0, a2_ = 0.0;
    double x1_ = 0.0, x2_ = 0.0, y1_ = 0.0, y2_ = 0.0;
    double sampleRateHz_ = 44100.0;
    double cutoffHz_ = 10000.0;
};
