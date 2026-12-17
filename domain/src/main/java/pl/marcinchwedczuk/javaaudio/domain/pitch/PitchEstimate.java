package pl.marcinchwedczuk.javaaudio.domain.pitch;

/**
 * Result of pitch detection on one analysis window.
 *
 * @param frequencyHz detected fundamental frequency, {@code NaN} if none was found
 * @param clarity     how periodic the window is: 1 = perfectly periodic, 0 = noise
 * @param levelDb     RMS level of the window in dBFS
 * @param voiced      whether this window counts as voiced speech (periodic and loud enough)
 */
public record PitchEstimate(double frequencyHz, double clarity, double levelDb, boolean voiced) {
    public static PitchEstimate unvoiced(double clarity, double levelDb) {
        return new PitchEstimate(Double.NaN, clarity, levelDb, false);
    }
}
