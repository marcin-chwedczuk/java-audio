package pl.marcinchwedczuk.javaaudio.domain.hearing;

import java.util.List;

/**
 * Which frequencies an audiogram test covers, in test order.
 * Following clinical practice the test starts at 1 kHz (easy to hear), goes up,
 * and then down. The full test re-tests 1 kHz as a reliability check.
 */
public enum AudiogramMode {
    QUICK("Quick audiogram", List.of(1000.0, 2000.0, 4000.0, 8000.0, 12000.0, 500.0), false),

    FULL("Full audiogram", List.of(
            1000.0, 2000.0, 3000.0, 4000.0, 6000.0, 8000.0,
            10000.0, 12000.0, 14000.0, 16000.0,
            500.0, 250.0), true);

    private final String displayName;
    private final List<Double> frequencies;
    private final boolean retest1k;

    AudiogramMode(String displayName, List<Double> frequencies, boolean retest1k) {
        this.displayName = displayName;
        this.frequencies = frequencies;
        this.retest1k = retest1k;
    }

    public String displayName() {
        return displayName;
    }

    public List<Double> frequencies() {
        return frequencies;
    }

    /** Whether 1 kHz is tested again after the high frequencies. */
    public boolean retest1k() {
        return retest1k;
    }
}
