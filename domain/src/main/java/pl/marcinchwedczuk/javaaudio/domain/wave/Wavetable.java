package pl.marcinchwedczuk.javaaudio.domain.wave;

import java.util.Objects;

/**
 * One cycle of a wave pre-rendered into equally spaced samples, for fast playback.
 * Immutable and therefore safe to share between the UI and the audio thread.
 */
public final class Wavetable {
    public static final int DEFAULT_SIZE = 2048;

    private final float[] samples;

    private Wavetable(float[] samples) {
        this.samples = samples;
    }

    public static Wavetable of(WaveShape shape) {
        return of(shape, DEFAULT_SIZE);
    }

    public static Wavetable of(WaveShape shape, int size) {
        Objects.requireNonNull(shape);
        if (size < 2) {
            throw new IllegalArgumentException("size must be >= 2");
        }

        float[] samples = new float[size];
        for (int i = 0; i < size; i++) {
            samples[i] = (float) shape.valueAt((double) i / size);
        }
        return new Wavetable(samples);
    }

    public int size() {
        return samples.length;
    }

    /** Sample {@code index} of the table (no interpolation). */
    public float sample(int index) {
        return samples[index];
    }

    /**
     * Value at the given phase (wrapped into {@code [0, 1)}),
     * linearly interpolated between neighbouring samples.
     */
    public double valueAt(double phase) {
        double pos = (phase - Math.floor(phase)) * samples.length;
        int i0 = (int) pos;
        if (i0 >= samples.length) i0 = samples.length - 1;  // guard against rounding
        int i1 = (i0 + 1 == samples.length) ? 0 : i0 + 1;
        double t = pos - i0;
        return samples[i0] + (samples[i1] - samples[i0]) * t;
    }
}
