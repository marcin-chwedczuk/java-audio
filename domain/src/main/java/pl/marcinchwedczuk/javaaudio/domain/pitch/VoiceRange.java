package pl.marcinchwedczuk.javaaudio.domain.pitch;

/**
 * Typical speaking-pitch ranges. The boundaries are common rules of thumb
 * (sources differ by 10-20 Hz), and pitch is only one part of how a voice is
 * perceived: resonance matters at least as much.
 */
public enum VoiceRange {
    MALE("Male", 0, 145),
    ANDROGYNOUS("Androgynous", 145, 175),
    FEMALE("Female", 175, Double.POSITIVE_INFINITY);

    private final String displayName;
    private final double fromHz;
    private final double toHz;

    VoiceRange(String displayName, double fromHz, double toHz) {
        this.displayName = displayName;
        this.fromHz = fromHz;
        this.toHz = toHz;
    }

    public String displayName() { return displayName; }

    /** Inclusive lower bound. */
    public double fromHz() { return fromHz; }

    /** Exclusive upper bound. */
    public double toHz() { return toHz; }

    public static VoiceRange of(double hz) {
        if (hz < MALE.toHz) return MALE;
        if (hz < ANDROGYNOUS.toHz) return ANDROGYNOUS;
        return FEMALE;
    }
}
