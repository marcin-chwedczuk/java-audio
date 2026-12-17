package pl.marcinchwedczuk.javaaudio.domain.pitch;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

/**
 * Session statistics of voiced pitch: median, typical spread and time in each
 * {@link VoiceRange}. Each added value stands for one analysis frame.
 */
public final class PitchStatistics {
    private double[] semitones = new double[1024];
    private int count = 0;
    private final EnumMap<VoiceRange, Integer> perRange = new EnumMap<>(VoiceRange.class);
    private final double frameSeconds;

    public PitchStatistics(double frameSeconds) {
        this.frameSeconds = frameSeconds;
        reset();
    }

    public void add(double hz) {
        if (Double.isNaN(hz)) return;
        if (count == semitones.length) semitones = Arrays.copyOf(semitones, count * 2);
        semitones[count++] = Notes.semitones(hz);
        perRange.merge(VoiceRange.of(hz), 1, Integer::sum);
    }

    public void reset() {
        count = 0;
        for (VoiceRange r : VoiceRange.values()) perRange.put(r, 0);
    }

    public boolean isEmpty() {
        return count == 0;
    }

    public double voicedSeconds() {
        return count * frameSeconds;
    }

    /** Percentile {@code p} in [0, 100] of the pitch in Hz (computed on the log scale). */
    public double percentileHz(double p) {
        if (count == 0) return Double.NaN;
        double[] sorted = Arrays.copyOf(semitones, count);
        Arrays.sort(sorted);
        double pos = p / 100 * (count - 1);
        int i = (int) Math.floor(pos);
        double t = pos - i;
        double v = i + 1 < count ? sorted[i] * (1 - t) + sorted[i + 1] * t : sorted[i];
        return Notes.frequency(v);
    }

    public double medianHz() {
        return percentileHz(50);
    }

    /** Fraction of voiced time in each range; all zero when empty. */
    public Map<VoiceRange, Double> rangeShares() {
        var shares = new EnumMap<VoiceRange, Double>(VoiceRange.class);
        for (VoiceRange r : VoiceRange.values()) {
            shares.put(r, count == 0 ? 0.0 : perRange.get(r) / (double) count);
        }
        return shares;
    }
}
