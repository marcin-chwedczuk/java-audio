package pl.marcinchwedczuk.javaaudio.domain.wave;

/**
 * A point of a single wave cycle.
 *
 * @param x position within the cycle, {@code 0.0} (start) to {@code 1.0} (end)
 * @param y amplitude, {@code -1.0} to {@code 1.0}
 */
public record WavePoint(double x, double y) {
    public WavePoint {
        if (!(x >= 0.0 && x <= 1.0)) {
            throw new IllegalArgumentException("x must be in [0, 1], was: " + x);
        }
        if (!(y >= -1.0 && y <= 1.0)) {
            throw new IllegalArgumentException("y must be in [-1, 1], was: " + y);
        }
    }

    /** Creates a point, clamping coordinates to the valid range. */
    public static WavePoint clamped(double x, double y) {
        return new WavePoint(clamp(x, 0.0, 1.0), clamp(y, -1.0, 1.0));
    }

    private static double clamp(double v, double min, double max) {
        if (Double.isNaN(v)) {
            throw new IllegalArgumentException("NaN coordinate");
        }
        return Math.clamp(v, min, max);
    }
}
