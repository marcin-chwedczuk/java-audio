package pl.marcinchwedczuk.javaaudio.domain.wave;

import java.util.ArrayList;
import java.util.List;

/**
 * Standard wave shapes, as editable points.
 * <p>
 * Shapes are phase-shifted where needed so that the first and the last point
 * have the same value (see {@link WaveShape} invariants). A phase shift does not
 * change how a periodic wave sounds.
 */
public enum WavePreset {
    /**
     * Sine from 12 points (every 30 degrees) with smooth interpolation.
     * Max error vs. a true sine is ~0.24%, THD ~0.18% - already below
     * the quantization noise of an 8-bit DAC.
     */
    SINE("Sine") {
        @Override
        public WaveShape shape() {
            int n = 12;
            var pts = new ArrayList<WavePoint>(n + 1);
            for (int k = 0; k <= n; k++) {
                double y = (k == 0 || k == n) ? 0.0 : Math.sin(2 * Math.PI * k / n);
                pts.add(new WavePoint((double) k / n, y));
            }
            return WaveShape.of(Interpolation.SMOOTH, pts);
        }
    },

    /** Square wave, 50% duty cycle, starting in the middle of the high half. */
    SQUARE("Square") {
        @Override
        public WaveShape shape() {
            return WaveShape.of(Interpolation.LINEAR, List.of(
                    new WavePoint(0.0, 1.0),
                    new WavePoint(0.25, 1.0),
                    new WavePoint(0.25, -1.0),
                    new WavePoint(0.75, -1.0),
                    new WavePoint(0.75, 1.0),
                    new WavePoint(1.0, 1.0)));
        }
    },

    /** Triangle wave, in phase with the sine. */
    TRIANGLE("Triangle") {
        @Override
        public WaveShape shape() {
            return WaveShape.of(Interpolation.LINEAR, List.of(
                    new WavePoint(0.0, 0.0),
                    new WavePoint(0.25, 1.0),
                    new WavePoint(0.75, -1.0),
                    new WavePoint(1.0, 0.0)));
        }
    },

    /** Rising sawtooth, starting at zero. */
    SAWTOOTH("Sawtooth") {
        @Override
        public WaveShape shape() {
            return WaveShape.of(Interpolation.LINEAR, List.of(
                    new WavePoint(0.0, 0.0),
                    new WavePoint(0.5, 1.0),
                    new WavePoint(0.5, -1.0),
                    new WavePoint(1.0, 0.0)));
        }
    };

    private final String displayName;

    WavePreset(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public abstract WaveShape shape();
}
