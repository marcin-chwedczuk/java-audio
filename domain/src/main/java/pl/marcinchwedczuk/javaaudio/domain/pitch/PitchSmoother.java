package pl.marcinchwedczuk.javaaudio.domain.pitch;

import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * Turns the raw, frame-by-frame pitch estimates into a value fit for a meter.
 * <ul>
 *   <li><b>Voicing gate</b>: unvoiced frames (silence, "s", "f", breath) are ignored,
 *       they carry no pitch. They are not averaged in as zeros.</li>
 *   <li><b>Median filter</b> over the last {@link #MEDIAN_FRAMES} voiced frames removes
 *       isolated octave errors. At least {@link #MIN_FRAMES} voiced frames in a row are
 *       needed, so a single periodic blip of noise is not shown.</li>
 *   <li><b>Smoothing</b> is exponential with time constant {@link #TIME_CONSTANT_SECONDS},
 *       on the semitone (log) scale, which is how we hear pitch.</li>
 *   <li><b>Hold</b>: during gaps up to {@link #HOLD_SECONDS} (pauses between words)
 *       the value stays; after that it is cleared.</li>
 * </ul>
 * Times are seconds of audio ({@link PitchSample#timeSeconds()}).
 */
public final class PitchSmoother {
    public static final int MEDIAN_FRAMES = 5;
    public static final int MIN_FRAMES = 3;
    public static final double TIME_CONSTANT_SECONDS = 0.3;
    public static final double HOLD_SECONDS = 1.0;
    /** A gap longer than this starts a new phrase: the median window is restarted. */
    public static final double PHRASE_GAP_SECONDS = 0.1;

    private final ArrayDeque<Double> window = new ArrayDeque<>();
    private double lastVoicedTime = Double.NEGATIVE_INFINITY;
    private double smoothed = Double.NaN;   // semitones
    private double filtered = Double.NaN;   // semitones, median of the window

    /**
     * Processes one sample.
     *
     * @return the median-filtered pitch of this frame in Hz, or {@code NaN} if the
     *         frame does not count (unvoiced, or not enough voiced frames yet)
     */
    public double update(PitchSample sample) {
        double t = sample.timeSeconds();
        PitchEstimate e = sample.estimate();

        if (!e.voiced() || Double.isNaN(e.frequencyHz())) {
            if (t - lastVoicedTime > HOLD_SECONDS) {
                smoothed = Double.NaN;
            }
            filtered = Double.NaN;
            return Double.NaN;
        }

        double gap = t - lastVoicedTime;
        if (gap > PHRASE_GAP_SECONDS) window.clear();
        lastVoicedTime = t;

        window.addLast(Notes.semitones(e.frequencyHz()));
        if (window.size() > MEDIAN_FRAMES) window.removeFirst();
        if (window.size() < MIN_FRAMES) {
            filtered = Double.NaN;
            return Double.NaN;
        }

        filtered = median();
        if (Double.isNaN(smoothed)) {
            smoothed = filtered;
        } else {
            double dt = Math.min(gap, 0.05);
            smoothed += (filtered - smoothed) * (1 - Math.exp(-dt / TIME_CONSTANT_SECONDS));
        }
        return Notes.frequency(filtered);
    }

    /** Smoothed pitch for the meter in Hz, or {@code NaN} when there is nothing to show. */
    public double displayHz() {
        return Double.isNaN(smoothed) ? Double.NaN : Notes.frequency(smoothed);
    }

    public void reset() {
        window.clear();
        lastVoicedTime = Double.NEGATIVE_INFINITY;
        smoothed = Double.NaN;
        filtered = Double.NaN;
    }

    private double median() {
        double[] values = window.stream().mapToDouble(Double::doubleValue).toArray();
        Arrays.sort(values);
        int n = values.length;
        return n % 2 == 1 ? values[n / 2] : (values[n / 2 - 1] + values[n / 2]) / 2;
    }
}
