package pl.marcinchwedczuk.javaaudio.domain.hearing;

/** Level conversions and safety limits for test tones. */
public final class Levels {
    private Levels() { }

    /**
     * Hard upper limit of any test tone. A sine at this level is ~ -3 dB below what
     * the format can represent; the procedures use lower limits (see their constants).
     */
    public static final double ABSOLUTE_MAX_DBFS = -6.0;

    /** Peak amplitude of a sine with the given level (0 dBFS = full-scale sine). */
    public static double amplitude(double dbfs) {
        return Math.pow(10, Math.min(dbfs, ABSOLUTE_MAX_DBFS) / 20.0);
    }
}
