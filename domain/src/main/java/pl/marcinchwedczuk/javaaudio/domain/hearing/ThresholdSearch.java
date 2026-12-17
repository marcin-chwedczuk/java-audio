package pl.marcinchwedczuk.javaaudio.domain.hearing;

import java.util.HashMap;
import java.util.Map;

/**
 * Finds the hearing threshold for one ear and frequency using the modified
 * Hughson-Westlake method used in clinical pure-tone audiometry:
 * <ul>
 *     <li>heard - next tone 10 dB quieter,</li>
 *     <li>not heard - next tone 5 dB louder,</li>
 *     <li>the threshold is the quietest level heard on 2 ascending presentations
 *     (a presentation is ascending when the previous tone was not heard).</li>
 * </ul>
 * Levels are in dBFS and always multiples of 5 dB.
 */
public final class ThresholdSearch {
    public static final int STEP_DOWN_DB = 10;
    public static final int STEP_UP_DB = 5;
    public static final int REQUIRED_ASCENDING_HITS = 2;
    /** Safety net against endless searches (e.g. inconsistent answers). */
    public static final int MAX_PRESENTATIONS = 30;

    private final int minLevel;
    private final int maxLevel;

    private int level;
    private boolean previousMissed = false;
    private int presentations = 0;
    private final Map<Integer, Integer> ascendingHits = new HashMap<>();
    private int missesAtMaxLevel = 0;
    private int floorHits = 0;

    private HearingThreshold.Kind resultKind;
    private int resultLevel;

    /**
     * @param startLevel first level, should be clearly audible
     * @param minLevel   quietest level that can be presented
     * @param maxLevel   loudest level that can be presented (safety limit)
     */
    public ThresholdSearch(int startLevel, int minLevel, int maxLevel) {
        if (minLevel > startLevel || startLevel > maxLevel) {
            throw new IllegalArgumentException("Expected minLevel <= startLevel <= maxLevel");
        }
        this.minLevel = minLevel;
        this.maxLevel = maxLevel;
        this.level = startLevel;
    }

    /** Level of the next tone to present, in dBFS. */
    public int currentLevel() {
        return level;
    }

    public boolean isDone() {
        return resultKind != null;
    }

    public HearingThreshold.Kind resultKind() {
        requireDone();
        return resultKind;
    }

    /** Threshold in dBFS ({@link HearingThreshold.Kind#NO_RESPONSE}: the max level). */
    public int resultLevel() {
        requireDone();
        return resultLevel;
    }

    /** Records the listener's response to the tone at {@link #currentLevel()}. */
    public void record(boolean heard) {
        if (isDone()) throw new IllegalStateException("Search already finished");
        presentations++;

        if (heard && previousMissed) {
            int hits = ascendingHits.merge(level, 1, Integer::sum);
            if (hits >= REQUIRED_ASCENDING_HITS) {
                finish(HearingThreshold.Kind.THRESHOLD, level);
                return;
            }
        }

        if (heard) {
            if (level == minLevel && ++floorHits >= REQUIRED_ASCENDING_HITS) {
                // Heard even the quietest tone we can play.
                finish(HearingThreshold.Kind.BELOW_RANGE, minLevel);
                return;
            }
            level = Math.max(minLevel, level - STEP_DOWN_DB);
            previousMissed = false;
        } else {
            if (level == maxLevel && ++missesAtMaxLevel >= REQUIRED_ASCENDING_HITS) {
                finish(HearingThreshold.Kind.NO_RESPONSE, maxLevel);
                return;
            }
            level = Math.min(maxLevel, level + STEP_UP_DB);
            previousMissed = true;
        }

        if (presentations >= MAX_PRESENTATIONS) {
            finishWithBestEstimate();
        }
    }

    private void finishWithBestEstimate() {
        // Quietest level heard at least once on the way up.
        ascendingHits.keySet().stream()
                .min(Integer::compare)
                .ifPresentOrElse(
                        l -> finish(HearingThreshold.Kind.THRESHOLD, l),
                        () -> finish(HearingThreshold.Kind.NO_RESPONSE, maxLevel));
    }

    private void finish(HearingThreshold.Kind kind, int level) {
        this.resultKind = kind;
        this.resultLevel = level;
    }

    private void requireDone() {
        if (!isDone()) throw new IllegalStateException("Search not finished");
    }
}
