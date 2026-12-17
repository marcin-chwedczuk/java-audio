package pl.marcinchwedczuk.javaaudio.domain.pitch;

import java.util.Random;
import java.util.function.DoubleUnaryOperator;

/** Voice-like test signals: a harmonic series with formant-like emphasis. */
final class SyntheticVoice {
    private SyntheticVoice() { }

    /**
     * @param pitchHz       fundamental as a function of time in seconds
     * @param skipHarmonics harmonics 1..skipHarmonics are left out (1 = missing fundamental)
     */
    static float[] generate(DoubleUnaryOperator pitchHz, double seconds, double rate,
                            double amplitude, int skipHarmonics, double noise, long seed) {
        int n = (int) (seconds * rate);
        float[] out = new float[n];
        var random = new Random(seed);
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double f0 = pitchHz.applyAsDouble(i / rate);
            phase += 2 * Math.PI * f0 / rate;
            double v = 0;
            for (int k = skipHarmonics + 1; k * f0 < Math.min(4000, rate / 2); k++) {
                // Emphasis around 500-900 Hz like a vowel's first formant:
                // the 3rd-5th harmonics are louder than the fundamental.
                double h = k * f0;
                double formant = 1 + 3 * Math.exp(-Math.pow((h - 700) / 250, 2));
                v += formant / k * Math.sin(k * phase);
            }
            out[i] = (float) (amplitude * v / 4 + noise * random.nextGaussian());
        }
        return out;
    }

    static float[] steady(double hz, double seconds, double rate) {
        return generate(t -> hz, seconds, rate, 0.3, 0, 0, 1);
    }

    static double[] toDouble(float[] f) {
        double[] d = new double[f.length];
        for (int i = 0; i < f.length; i++) d[i] = f[i];
        return d;
    }
}
