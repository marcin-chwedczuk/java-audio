package pl.marcinchwedczuk.javaaudio.domain.scope;

import java.util.List;

/**
 * One screen of samples.
 *
 * @param samples          {@code samples[channel][k]}; a little wider than the window, for drawing
 * @param firstSampleTime  time of {@code samples[c][0]} in seconds relative to the trigger point
 *                         (the middle of the screen); fractional, which keeps triggered waves still
 * @param windowSeconds    the screen spans {@code [-windowSeconds/2, +windowSeconds/2]}
 * @param triggered        false for free-running (Auto mode without a trigger)
 * @param measurements     per channel, measured over the screen or at least {@link Oscilloscope#MIN_MEASURE_SECONDS}
 */
public record ScopeFrame(double sampleRate, float[][] samples, double firstSampleTime,
                         double windowSeconds, boolean triggered, List<ChannelMeasurement> measurements) {
    public int channels() {
        return samples.length;
    }

    /** Time of sample {@code k} relative to the trigger point. */
    public double timeOf(int k) {
        return firstSampleTime + k / sampleRate;
    }

    /** Linearly interpolated value at time {@code t} (relative to the trigger), NaN outside the data. */
    public double valueAt(int channel, double t) {
        double k = (t - firstSampleTime) * sampleRate;
        int k0 = (int) Math.floor(k);
        float[] s = samples[channel];
        if (k0 < 0 || k0 + 1 >= s.length) return Double.NaN;
        double f = k - k0;
        return s[k0] * (1 - f) + s[k0 + 1] * f;
    }
}
