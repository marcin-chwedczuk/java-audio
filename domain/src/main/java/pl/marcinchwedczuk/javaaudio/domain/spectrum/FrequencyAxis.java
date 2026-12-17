package pl.marcinchwedczuk.javaaudio.domain.spectrum;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Maps frequencies to positions on a spectrogram's frequency axis
 * ({@code 0} = bottom/min frequency, {@code 1} = top/max frequency) and
 * resamples FFT bins to pixel rows.
 */
public final class FrequencyAxis {
    public enum Scale {
        /** Equal space per octave: bass and treble get the same room (how we hear). */
        LOG("Logarithmic"),
        /** Equal space per Hz: harmonics are evenly spaced (SDR style). */
        LINEAR("Linear");

        private final String displayName;

        Scale(String displayName) {
            this.displayName = displayName;
        }

        public String displayName() {
            return displayName;
        }
    }

    /** Lowest frequency on a log axis (0 Hz cannot be shown on a log scale). */
    public static final double LOG_MIN_HZ = 20;

    private final Scale scale;
    private final double minHz;
    private final double maxHz;

    public FrequencyAxis(Scale scale, double maxHz) {
        this.scale = Objects.requireNonNull(scale);
        this.minHz = scale == Scale.LOG ? LOG_MIN_HZ : 0;
        this.maxHz = maxHz;
        if (!(maxHz > minHz)) throw new IllegalArgumentException("maxHz too low: " + maxHz);
    }

    public Scale scale() {
        return scale;
    }

    public double minHz() {
        return minHz;
    }

    public double maxHz() {
        return maxHz;
    }

    /** Position of {@code hz}: 0 at {@link #minHz()}, 1 at {@link #maxHz()}. */
    public double toPosition(double hz) {
        return switch (scale) {
            case LOG -> Math.log(Math.max(hz, minHz) / minHz) / Math.log(maxHz / minHz);
            case LINEAR -> (hz - minHz) / (maxHz - minHz);
        };
    }

    /** Inverse of {@link #toPosition(double)}. */
    public double toFrequency(double position) {
        return switch (scale) {
            case LOG -> minHz * Math.pow(maxHz / minHz, position);
            case LINEAR -> minHz + position * (maxHz - minHz);
        };
    }

    /**
     * Resamples a spectrum to {@code rows} pixel rows, row 0 = bottom (min frequency).
     * Where a row covers several FFT bins (high frequencies on a log axis), the
     * strongest bin is used, so narrow peaks are never lost. Where a row covers
     * less than a bin (low frequencies on a log axis), neighbouring bins are interpolated.
     */
    public double[] resample(SpectrumFrame frame, int rows) {
        double[] out = new double[rows];
        double binHz = frame.binHz();
        double[] levels = frame.levelsDb();

        for (int r = 0; r < rows; r++) {
            double fLo = toFrequency((double) r / rows);
            double fHi = toFrequency((double) (r + 1) / rows);
            int kLo = (int) Math.ceil(fLo / binHz);
            int kHi = (int) Math.floor(fHi / binHz);

            if (kHi >= kLo && kLo < levels.length) {
                double max = Double.NEGATIVE_INFINITY;
                for (int k = Math.max(0, kLo); k <= Math.min(kHi, levels.length - 1); k++) {
                    max = Math.max(max, levels[k]);
                }
                out[r] = max;
            } else {
                out[r] = frame.levelAt((fLo + fHi) / 2);
            }
        }
        return out;
    }

    /** Frequencies worth labelling on this axis. */
    public List<Double> ticks() {
        var ticks = new ArrayList<Double>();
        if (scale == Scale.LOG) {
            for (double decade = 10; decade <= maxHz; decade *= 10) {
                for (double m : new double[]{1, 2, 5}) {
                    double f = decade * m;
                    if (f >= minHz && f <= maxHz) ticks.add(f);
                }
            }
        } else {
            double step = niceStep(maxHz - minHz);
            for (double f = 0; f <= maxHz + 1e-9; f += step) ticks.add(f);
        }
        return ticks;
    }

    /** About 6-12 ticks: 1, 2 or 5 times a power of ten. */
    private static double niceStep(double range) {
        double raw = range / 8;
        double pow = Math.pow(10, Math.floor(Math.log10(raw)));
        for (double m : new double[]{1, 2, 5, 10}) {
            if (m * pow >= raw) return m * pow;
        }
        return 10 * pow;
    }
}
