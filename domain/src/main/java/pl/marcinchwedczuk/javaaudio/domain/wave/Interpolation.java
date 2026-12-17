package pl.marcinchwedczuk.javaaudio.domain.wave;

/**
 * How the wave goes from one point to the next.
 */
public enum Interpolation {
    /** Holds the value of the left point until the next point (sample and hold). */
    STEP("Step"),

    /** Straight line between points. */
    LINEAR("Linear"),

    /**
     * Smooth curve through the points: monotone cubic (Steffen's method),
     * periodic across the cycle boundary. Never overshoots the points,
     * so the wave stays within the points' amplitude range.
     */
    SMOOTH("Smooth");

    private final String displayName;

    Interpolation(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
