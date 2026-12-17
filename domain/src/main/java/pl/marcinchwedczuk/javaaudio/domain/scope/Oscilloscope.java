package pl.marcinchwedczuk.javaaudio.domain.scope;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds trigger points in recorded audio and cuts screens ({@link ScopeFrame}s) around them.
 * <p>
 * Called from the UI thread at the frame rate: each {@link #poll} looks at the audio
 * recorded since the last trigger and returns a frame centered on the newest trigger
 * (sub-sample accurate, so periodic waves stand still), a free-running frame
 * (Auto mode, no trigger for a while), or null when there is nothing new to show.
 */
public final class Oscilloscope {
    /** Measurements use at least this much audio, so low frequencies on a short screen still get a frequency. */
    public static final double MIN_MEASURE_SECONDS = 0.2;
    /** Auto mode free-runs after this long without a trigger (or a screen's time, if longer). */
    public static final double AUTO_TIMEOUT_SECONDS = 0.1;

    private final ScopeInput input;
    private long lastTrigger = Long.MIN_VALUE;
    /** Audio before this frame index was already searched for triggers. */
    private long searchedTo = Long.MIN_VALUE;

    public Oscilloscope(ScopeInput input) {
        this.input = input;
    }

    /** Forgets the last trigger (e.g. when arming a single capture). */
    public void rearm(long fromFrame) {
        lastTrigger = fromFrame;
        searchedTo = fromFrame;
    }

    public long recordedFrames() {
        SampleRing ring = input.ring();
        return ring == null ? 0 : ring.written();
    }

    public ScopeFrame poll(ScopeSettings s) {
        SampleRing ring = input.ring();
        if (ring == null) return null;
        double rate = ring.sampleRate();
        long total = ring.written();
        long oldest = ring.oldest();
        int n = (int) Math.ceil(s.windowSeconds() * rate);
        int half = n / 2 + 2;  // samples needed on each side of the trigger (with margin for drawing)
        int channel = Math.min(s.triggerChannel(), ring.channels() - 1);
        long autoTimeout = Math.max((long) (AUTO_TIMEOUT_SECONDS * rate), n);

        // Search only audio not searched yet, so a one-off event is never skipped (Normal / Single)
        // and old audio is not scanned again. Triggers need a full half screen after them,
        // so the newest half screen is searched on the next poll.
        long searchTo = total - half;
        long searchFrom = oldest + half;
        if (searchedTo != Long.MIN_VALUE) searchFrom = Math.max(searchFrom, searchedTo);
        if (lastTrigger != Long.MIN_VALUE) searchFrom = Math.max(searchFrom, lastTrigger + 1);

        if (searchTo > searchFrom) {
            searchedTo = searchTo;
            double t = findLastTrigger(ring, channel, s, Math.max(oldest + 1, searchFrom - n), searchFrom, searchTo);
            if (!Double.isNaN(t)) {
                lastTrigger = (long) Math.floor(t);
                return frame(ring, t, half, n, true);
            }
        }

        boolean noRecentTrigger = lastTrigger == Long.MIN_VALUE || total - lastTrigger > autoTimeout + half;
        if (s.mode() == TriggerMode.AUTO && noRecentTrigger && total - oldest >= 2L * half) {
            return frame(ring, total - half - 1, half, n, false);
        }
        return null;
    }

    /**
     * Newest (or with {@link ScopeSettings#earliest()} the first) trigger crossing in {@code [acceptFrom, to)}, scanning from {@code scanFrom} so the
     * hysteresis can arm before {@code acceptFrom}. Returns a fractional frame index or NaN.
     */
    private static double findLastTrigger(SampleRing ring, int channel, ScopeSettings s,
                                          long scanFrom, long acceptFrom, long to) {
        int count = (int) (to - scanFrom);
        float[][] buf = new float[ring.channels()][count];
        if (!ring.copy(scanFrom, count, buf)) return Double.NaN;
        float[] x = buf[channel];

        double sign = s.edge() == TriggerEdge.RISING ? 1 : -1;
        double level = sign * s.level();
        double armLevel = level - Math.max(s.hysteresis(), 1e-6);
        boolean armed = false;
        double found = Double.NaN;
        for (int i = 1; i < count; i++) {
            double prev = sign * x[i - 1], cur = sign * x[i];
            if (cur < armLevel) armed = true;
            if (armed && prev < level && cur >= level) {
                armed = false;
                if (scanFrom + i >= acceptFrom) {
                    found = scanFrom + (i - 1) + (level - prev) / (cur - prev);
                    if (s.earliest()) break;
                }
            }
        }
        return found;
    }

    private static ScopeFrame frame(SampleRing ring, double trigger, int half, int n, boolean triggered) {
        double rate = ring.sampleRate();
        long start = (long) Math.floor(trigger) - half;
        int count = 2 * half + 1;
        float[][] samples = new float[ring.channels()][count];
        if (!ring.copy(start, count, samples)) return null;

        // Measurements over the screen, or the last MIN_MEASURE_SECONDS ending at the screen's end.
        int measureCount = (int) Math.max(count, MIN_MEASURE_SECONDS * rate);
        long measureStart = Math.max(ring.oldest(), start + count - measureCount);
        measureCount = (int) (start + count - measureStart);
        float[][] measureBuf = new float[ring.channels()][measureCount];
        List<ChannelMeasurement> measurements = new ArrayList<>();
        boolean ok = ring.copy(measureStart, measureCount, measureBuf);
        for (int c = 0; c < ring.channels(); c++) {
            measurements.add(ok
                    ? ChannelMeasurement.of(measureBuf[c], measureCount, rate)
                    : ChannelMeasurement.of(samples[c], count, rate));
        }
        return new ScopeFrame(rate, samples, (start - trigger) / rate, n / rate, triggered, measurements);
    }
}
