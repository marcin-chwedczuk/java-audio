package pl.marcinchwedczuk.javaaudio.domain.hearing;

/**
 * Result of a threshold search for one ear and frequency.
 *
 * @param levelDbfs quietest level heard; for {@link Kind#NO_RESPONSE} the max level
 *                  that was not heard, for {@link Kind#BELOW_RANGE} the min level
 */
public record HearingThreshold(Ear ear, double frequency, Kind kind, int levelDbfs) {
    public enum Kind {
        /** Threshold found. */
        THRESHOLD,
        /** Not heard even at the max level. */
        NO_RESPONSE,
        /** Heard even at the min level; real threshold is lower. */
        BELOW_RANGE
    }

    public boolean isHeard() {
        return kind != Kind.NO_RESPONSE;
    }
}
