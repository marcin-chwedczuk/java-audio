package pl.marcinchwedczuk.javaaudio.domain.wave;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * A single cycle of a periodic wave, defined by points and the interpolation
 * used between them. Immutable: every edit returns a new shape.
 *
 * <h2>Invariants</h2>
 * <ul>
 *     <li>At least two points; the first at {@code x = 0}, the last at {@code x = 1}.</li>
 *     <li>The first and the last point have the same {@code y} (the cycle is closed,
 *     so there is no jump at the cycle boundary). They are "endpoints": they cannot
 *     be removed or moved horizontally, and moving one vertically moves the other.</li>
 *     <li>Points are sorted by {@code x}. Two neighbouring points may share the same
 *     {@code x} - this makes a vertical edge (e.g. in a square wave) - but never three.
 *     This also applies across the cycle boundary.</li>
 * </ul>
 *
 * <h2>Interpolation</h2>
 * Each segment (between point {@code i} and {@code i + 1}) has its own
 * {@link Interpolation}. For now the UI sets all segments at once
 * ({@link #withInterpolation(Interpolation)}); per-segment editing can be added later
 * without changing this model. Segments of zero length (vertical edges) split the
 * curve: smooth interpolation is computed independently on each side of an edge.
 */
public final class WaveShape {
    private final List<WavePoint> points;
    private final List<Interpolation> segments;

    /** Slopes at each point used by {@link Interpolation#SMOOTH}. */
    private final double[] slopes;

    private WaveShape(List<WavePoint> points, List<Interpolation> segments) {
        this.points = List.copyOf(points);
        this.segments = List.copyOf(segments);
        validate(this.points, this.segments);
        this.slopes = computeSteffenSlopes(this.points);
    }

    // ------------------------------------------------------------------
    // Factory methods
    // ------------------------------------------------------------------

    public static WaveShape of(Interpolation interpolation, List<WavePoint> points) {
        Objects.requireNonNull(interpolation);
        return new WaveShape(points, Collections.nCopies(Math.max(0, points.size() - 1), interpolation));
    }

    public static WaveShape of(Interpolation interpolation, WavePoint... points) {
        return of(interpolation, List.of(points));
    }

    /** A flat (silent) wave with only the two endpoints. */
    public static WaveShape flat() {
        return of(Interpolation.LINEAR, new WavePoint(0, 0), new WavePoint(1, 0));
    }

    // ------------------------------------------------------------------
    // Queries
    // ------------------------------------------------------------------

    public List<WavePoint> points() {
        return points;
    }

    public int pointCount() {
        return points.size();
    }

    public WavePoint point(int index) {
        return points.get(index);
    }

    /** Interpolation of the segment between point {@code index} and {@code index + 1}. */
    public Interpolation segmentInterpolation(int index) {
        return segments.get(index);
    }

    /**
     * Interpolation used by all segments, or {@code null} if segments use
     * different interpolations.
     */
    public Interpolation interpolation() {
        Interpolation first = segments.getFirst();
        return segments.stream().allMatch(first::equals) ? first : null;
    }

    public boolean isEndpoint(int index) {
        return index == 0 || index == points.size() - 1;
    }

    public boolean isRemovable(int index) {
        return !isEndpoint(index);
    }

    /**
     * Value of the wave at the given phase. The phase is wrapped into
     * {@code [0, 1)}, so e.g. {@code 1.25} is the same as {@code 0.25}.
     *
     * @return amplitude in {@code [-1, 1]}
     */
    public double valueAt(double phase) {
        double x = phase - Math.floor(phase);

        int i = segmentIndexAt(x);
        WavePoint p0 = points.get(i);
        WavePoint p1 = points.get(i + 1);
        double h = p1.x() - p0.x();
        // segmentIndexAt never returns a zero-length segment.
        double t = (x - p0.x()) / h;

        double y = switch (segments.get(i)) {
            case STEP -> p0.y();
            case LINEAR -> p0.y() + (p1.y() - p0.y()) * t;
            case SMOOTH -> hermite(p0.y(), p1.y(), slopes[i] * h, slopes[i + 1] * h, t);
        };
        return Math.clamp(y, -1.0, 1.0);
    }

    // ------------------------------------------------------------------
    // Edits
    // ------------------------------------------------------------------

    /** Sets the same interpolation on all segments. */
    public WaveShape withInterpolation(Interpolation interpolation) {
        return of(interpolation, points);
    }

    /**
     * Moves a point, keeping all invariants: coordinates are clamped to the valid
     * range, inner points cannot pass their neighbours, endpoints move only
     * vertically and always together.
     */
    public WaveShape withPointMoved(int index, double x, double y) {
        Objects.checkIndex(index, points.size());
        var newPoints = new ArrayList<>(points);

        if (isEndpoint(index)) {
            double newY = Math.clamp(y, -1.0, 1.0);
            newPoints.set(0, new WavePoint(0.0, newY));
            newPoints.set(points.size() - 1, new WavePoint(1.0, newY));
        } else {
            double newX = constrainX(points, index, x, points.get(index).x());
            newPoints.set(index, WavePoint.clamped(newX, y));
        }

        return new WaveShape(newPoints, segments);
    }

    /**
     * Index at which {@link #withPointAdded(double, double)} inserts a point
     * at the given {@code x}.
     */
    public int insertionIndex(double x) {
        int i = 1;
        while (i < points.size() - 1 && points.get(i).x() <= x) {
            i++;
        }
        return i;
    }

    /**
     * Adds a new inner point. The new point splits an existing segment and both
     * halves keep that segment's interpolation. If there is no room for a point
     * at {@code x} (it would make three points share the same {@code x}),
     * the point is moved slightly to make room, or not added at all.
     */
    public WaveShape withPointAdded(double x, double y) {
        int index = insertionIndex(x);

        var newPoints = new ArrayList<>(points);
        newPoints.add(index, WavePoint.clamped(x, y));

        double newX = constrainX(newPoints, index, x, Double.NaN);
        if (Double.isNaN(newX)) {
            return this;
        }
        newPoints.set(index, WavePoint.clamped(newX, y));

        var newSegments = new ArrayList<>(segments);
        newSegments.add(index - 1, segments.get(index - 1));

        return new WaveShape(newPoints, newSegments);
    }

    /**
     * Removes an inner point; the two segments around it are merged
     * (the merged segment keeps the interpolation of the left one).
     * Endpoints cannot be removed.
     */
    public WaveShape withPointRemoved(int index) {
        Objects.checkIndex(index, points.size());
        if (!isRemovable(index)) {
            throw new IllegalArgumentException("Endpoints cannot be removed.");
        }

        var newPoints = new ArrayList<>(points);
        newPoints.remove(index);

        var newSegments = new ArrayList<>(segments);
        newSegments.remove(index);

        if (hasTripleX(newPoints)) {
            // E.g. removing the point between two vertical edges at the same x.
            throw new IllegalArgumentException(
                    "Removing this point would put three points at the same x.");
        }

        return new WaveShape(newPoints, newSegments);
    }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------

    /** Index of the segment containing {@code x} in {@code [0, 1)}; never a zero-length one. */
    private int segmentIndexAt(double x) {
        // Last i in [0, n-2] with points[i].x <= x. Because x < 1 and no three
        // points share the same x, points[i + 1].x > x.
        int lo = 0, hi = points.size() - 2;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (points.get(mid).x() <= x) lo = mid;
            else hi = mid - 1;
        }
        return lo;
    }

    /**
     * Clamps {@code x} for the inner point at {@code index} so it stays between its
     * neighbours and does not create three points with the same x.
     *
     * @return the constrained x, or {@code fallback} if there is no valid position
     */
    private static double constrainX(List<WavePoint> pts, int index, double x, double fallback) {
        int n = pts.size();
        if (index <= 0 || index >= n - 1) {
            return fallback;
        }

        double minX = pts.get(index - 1).x();
        if (isPairedWithPrevious(pts, index - 1)) {
            minX = Math.nextUp(minX);
        }
        double maxX = pts.get(index + 1).x();
        if (isPairedWithNext(pts, index + 1)) {
            maxX = Math.nextDown(maxX);
        }

        if (minX > maxX) {
            return fallback;
        }
        return Math.clamp(x, minX, maxX);
    }

    /** Whether point {@code i} forms a vertical edge with the point before it (wrapping around). */
    private static boolean isPairedWithPrevious(List<WavePoint> pts, int i) {
        int n = pts.size();
        if (i == 0) {
            // Previous of the first point is the point before the last one (shifted by -1).
            return n > 2 && pts.get(n - 2).x() == 1.0;
        }
        return pts.get(i - 1).x() == pts.get(i).x();
    }

    /** Whether point {@code i} forms a vertical edge with the point after it (wrapping around). */
    private static boolean isPairedWithNext(List<WavePoint> pts, int i) {
        int n = pts.size();
        if (i == n - 1) {
            // Next of the last point is the point after the first one (shifted by +1).
            return n > 2 && pts.get(1).x() == 0.0;
        }
        return pts.get(i + 1).x() == pts.get(i).x();
    }

    private static boolean hasTripleX(List<WavePoint> pts) {
        int n = pts.size();
        for (int i = 1; i < n - 1; i++) {
            if (pts.get(i - 1).x() == pts.get(i).x() && pts.get(i).x() == pts.get(i + 1).x()) {
                return true;
            }
        }
        // Across the cycle boundary: [.., (1, a), (1, b)] + [(0, b), (0, c), ..]
        return n > 3 && pts.get(1).x() == 0.0 && pts.get(n - 2).x() == 1.0;
    }

    private static void validate(List<WavePoint> pts, List<Interpolation> segs) {
        int n = pts.size();
        if (n < 2) {
            throw new IllegalArgumentException("A wave needs at least two points.");
        }
        if (segs.size() != n - 1) {
            throw new IllegalArgumentException("Expected " + (n - 1) + " segments, got " + segs.size());
        }
        if (pts.getFirst().x() != 0.0 || pts.getLast().x() != 1.0) {
            throw new IllegalArgumentException("The first point must be at x = 0 and the last one at x = 1.");
        }
        if (pts.getFirst().y() != pts.getLast().y()) {
            throw new IllegalArgumentException("The first and the last point must have the same y.");
        }
        for (int i = 1; i < n; i++) {
            if (pts.get(i).x() < pts.get(i - 1).x()) {
                throw new IllegalArgumentException("Points must be sorted by x.");
            }
        }
        if (hasTripleX(pts)) {
            throw new IllegalArgumentException("At most two points may share the same x.");
        }
    }

    /**
     * Slopes at points for a monotone cubic Hermite interpolation
     * (M. Steffen, "A simple method for monotonic interpolation in one dimension", 1990).
     * <p>
     * The wave is periodic, so the neighbours of the first/last point are taken from
     * the other side of the cycle. At a vertical edge only the segment on one side
     * exists and its secant slope is used, which keeps the curve monotone.
     */
    private static double[] computeSteffenSlopes(List<WavePoint> pts) {
        int n = pts.size();
        double[] d = new double[n];

        for (int i = 0; i < n; i++) {
            WavePoint p = pts.get(i);

            // Neighbours, wrapping around the cycle: the last point is the first one
            // shifted by +1, so the neighbour before the first point is pts[n-2] - 1
            // and the neighbour after the last point is pts[1] + 1.
            double prevX, prevY, nextX, nextY;
            if (i == 0) {
                prevX = pts.get(n - 2).x() - 1.0;
                prevY = pts.get(n - 2).y();
            } else {
                prevX = pts.get(i - 1).x();
                prevY = pts.get(i - 1).y();
            }
            if (i == n - 1) {
                nextX = pts.get(1).x() + 1.0;
                nextY = pts.get(1).y();
            } else {
                nextX = pts.get(i + 1).x();
                nextY = pts.get(i + 1).y();
            }

            double hL = p.x() - prevX;
            double hR = nextX - p.x();
            boolean hasLeft = hL > 0;
            boolean hasRight = hR > 0;

            if (hasLeft && hasRight) {
                double sL = (p.y() - prevY) / hL;
                double sR = (nextY - p.y()) / hR;
                double pi = (sL * hR + sR * hL) / (hL + hR);
                d[i] = (Math.signum(sL) + Math.signum(sR))
                        * Math.min(Math.min(Math.abs(sL), Math.abs(sR)), 0.5 * Math.abs(pi));
            } else if (hasLeft) {
                d[i] = (p.y() - prevY) / hL;
            } else if (hasRight) {
                d[i] = (nextY - p.y()) / hR;
            } else {
                d[i] = 0.0;
            }
        }

        return d;
    }

    /** Cubic Hermite on {@code t in [0, 1]}; {@code m0}, {@code m1} are tangents scaled by segment width. */
    private static double hermite(double y0, double y1, double m0, double m1, double t) {
        double t2 = t * t;
        double t3 = t2 * t;
        return (2 * t3 - 3 * t2 + 1) * y0
                + (t3 - 2 * t2 + t) * m0
                + (-2 * t3 + 3 * t2) * y1
                + (t3 - t2) * m1;
    }

    // ------------------------------------------------------------------

    @Override
    public boolean equals(Object o) {
        return o instanceof WaveShape other
                && points.equals(other.points)
                && segments.equals(other.segments);
    }

    @Override
    public int hashCode() {
        return Objects.hash(points, segments);
    }

    @Override
    public String toString() {
        return "WaveShape" + points + " " + segments;
    }
}
