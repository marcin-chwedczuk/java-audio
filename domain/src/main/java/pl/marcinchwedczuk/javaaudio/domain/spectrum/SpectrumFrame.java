package pl.marcinchwedczuk.javaaudio.domain.spectrum;

/**
 * Spectrum of one block of audio.
 *
 * @param levelsDb level of each FFT bin {@code 0 .. fftSize/2} in dBFS
 *                 (a full-scale sine reads 0 dBFS at its frequency)
 */
public record SpectrumFrame(double sampleRate, int fftSize, double[] levelsDb) {
    /** Width of one FFT bin in Hz. */
    public double binHz() {
        return sampleRate / fftSize;
    }

    public double nyquistHz() {
        return sampleRate / 2;
    }

    /**
     * Level at an arbitrary frequency, linearly interpolated (in dB)
     * between neighbouring bins.
     */
    public double levelAt(double hz) {
        double k = hz / binHz();
        if (k <= 0) return levelsDb[0];
        if (k >= levelsDb.length - 1) return levelsDb[levelsDb.length - 1];
        int k0 = (int) k;
        double t = k - k0;
        return levelsDb[k0] + (levelsDb[k0 + 1] - levelsDb[k0]) * t;
    }

    /** Strongest component between {@code fromHz} and {@code toHz}. */
    public Peak peak(double fromHz, double toHz) {
        int lo = Math.max(1, (int) Math.ceil(fromHz / binHz()));
        int hi = Math.min(levelsDb.length - 2, (int) Math.floor(toHz / binHz()));
        if (lo > hi) return new Peak(fromHz, Double.NEGATIVE_INFINITY);

        int best = lo;
        for (int k = lo + 1; k <= hi; k++) {
            if (levelsDb[k] > levelsDb[best]) best = k;
        }

        // Parabolic interpolation of the peak on the dB values: sub-bin frequency accuracy.
        double a = levelsDb[best - 1], b = levelsDb[best], c = levelsDb[best + 1];
        double denom = a - 2 * b + c;
        double offset = denom == 0 ? 0 : 0.5 * (a - c) / denom;
        offset = Math.clamp(offset, -0.5, 0.5);
        double level = b - 0.25 * (a - c) * offset;
        return new Peak((best + offset) * binHz(), level);
    }

    public record Peak(double frequencyHz, double levelDb) { }
}
