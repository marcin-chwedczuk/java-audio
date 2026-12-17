package pl.marcinchwedczuk.javaaudio.domain.pitch;

/**
 * Fundamental frequency estimation with the YIN algorithm
 * (de Cheveigné and Kawahara, 2002).
 * <p>
 * YIN finds the period at which the signal best matches a shifted copy of itself.
 * Unlike picking the strongest FFT peak, it finds the pitch we hear even when a
 * harmonic is louder than the fundamental, or the fundamental is missing
 * (e.g. telephone audio or small speakers).
 *
 * <h2>Steps</h2>
 * <ol>
 *   <li>difference function {@code d(tau) = sum (x[j] - x[j + tau])^2}</li>
 *   <li>cumulative mean normalized difference {@code d'(tau) = d(tau) * tau / sum_{k<=tau} d(k)}</li>
 *   <li>the first {@code tau} where {@code d'} drops below a threshold, refined to its local minimum
 *       (taking the first dip, not the deepest, avoids picking a multiple of the period)</li>
 *   <li>parabolic interpolation around that minimum for sub-sample accuracy</li>
 * </ol>
 */
public final class YinPitchDetector {
    /** Below this {@code d'} a dip counts as a period. The paper uses 0.10-0.15. */
    public static final double THRESHOLD = 0.15;

    /** Windows quieter than this are never voiced (background noise, breathing). */
    public static final double MIN_LEVEL_DBFS = -55;

    private final double sampleRate;
    private final int windowSize;
    private final int tauMin;
    private final int tauMax;
    private final double[] diff;

    /**
     * @param sampleRate  rate of the samples passed to {@link #detect}
     * @param minHz       lowest detectable pitch (sets the longest period searched)
     * @param maxHz       highest detectable pitch
     * @param windowSize  number of samples compared per lag (integration window)
     */
    public YinPitchDetector(double sampleRate, double minHz, double maxHz, int windowSize) {
        if (!(minHz > 0 && maxHz > minHz)) throw new IllegalArgumentException("bad range");
        this.sampleRate = sampleRate;
        this.windowSize = windowSize;
        this.tauMin = Math.max(2, (int) Math.floor(sampleRate / maxHz));
        this.tauMax = (int) Math.ceil(sampleRate / minHz);
        this.diff = new double[tauMax + 2];
    }

    /** Number of samples {@link #detect} needs: the window plus the longest lag searched. */
    public int requiredSamples() {
        return windowSize + tauMax + 1;
    }

    /**
     * Estimates the pitch of {@code x[offset .. offset + requiredSamples())}.
     */
    public PitchEstimate detect(double[] x, int offset) {
        if (x.length - offset < requiredSamples()) throw new IllegalArgumentException("too few samples");

        double energy = 0;
        for (int j = 0; j < windowSize; j++) energy += x[offset + j] * x[offset + j];
        double rms = Math.sqrt(energy / windowSize);
        double levelDb = 20 * Math.log10(Math.max(rms, 1e-12));

        // 1. Difference function
        for (int tau = 1; tau <= tauMax + 1; tau++) {
            double sum = 0;
            for (int j = 0; j < windowSize; j++) {
                double delta = x[offset + j] - x[offset + j + tau];
                sum += delta * delta;
            }
            diff[tau] = sum;
        }

        // 2. Cumulative mean normalized difference (in place)
        diff[0] = 1;
        double running = 0;
        for (int tau = 1; tau <= tauMax + 1; tau++) {
            running += diff[tau];
            diff[tau] = running == 0 ? 1 : diff[tau] * tau / running;
        }

        // 3. Absolute threshold: first dip below THRESHOLD, then its local minimum.
        int best = -1;
        for (int tau = tauMin; tau <= tauMax; tau++) {
            if (diff[tau] < THRESHOLD) {
                while (tau + 1 <= tauMax && diff[tau + 1] < diff[tau]) tau++;
                best = tau;
                break;
            }
        }
        if (best < 0) {
            // Not periodic enough. Report the clarity of the best dip anyway (useful for diagnostics).
            double min = 1;
            for (int tau = tauMin; tau <= tauMax; tau++) min = Math.min(min, diff[tau]);
            return PitchEstimate.unvoiced(1 - min, levelDb);
        }

        // 4. Parabolic interpolation
        double a = diff[best - 1], b = diff[best], c = diff[best + 1];
        double denom = a - 2 * b + c;
        double shift = denom == 0 ? 0 : Math.clamp(0.5 * (a - c) / denom, -0.5, 0.5);
        double period = best + shift;

        double clarity = Math.clamp(1 - b, 0, 1);
        boolean voiced = levelDb >= MIN_LEVEL_DBFS;
        return new PitchEstimate(sampleRate / period, clarity, levelDb, voiced);
    }
}
