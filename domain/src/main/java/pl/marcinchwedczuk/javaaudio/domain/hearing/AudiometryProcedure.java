package pl.marcinchwedczuk.javaaudio.domain.hearing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * Pure-tone audiometry for both ears: runs a {@link ThresholdSearch} for every
 * ear and frequency of an {@link AudiogramMode}, mixing in silent "catch" trials
 * to detect guessing. Independent of time: see {@link AudiometryRunner} for that.
 * <p>
 * Usage: {@link #nextTrial()}, present it, {@link #respond(boolean)}, repeat until
 * {@link #isDone()}.
 */
public final class AudiometryProcedure {
    /** Level of the first tone of each search; should be clearly audible after the volume setup. */
    public static final int START_LEVEL_DBFS = -40;
    /** Loudest tone the test ever plays (safety limit). */
    public static final int MAX_LEVEL_DBFS = -20;
    /** Quietest tone; limited by the output format's noise floor. */
    public static final int MIN_LEVEL_DBFS_24_BIT = -110;
    public static final int MIN_LEVEL_DBFS_16_BIT = -95;

    public static final double CATCH_TRIAL_PROBABILITY = 0.12;

    /** Difference of the two 1 kHz measurements above which results are flagged as unreliable. */
    public static final int RETEST_TOLERANCE_DB = 10;

    /**
     * A single presentation.
     *
     * @param catchTrial no tone is played; a "heard" response is a false alarm
     */
    public record Trial(Ear ear, double frequency, int levelDbfs, boolean catchTrial) { }

    private record Step(Ear ear, double frequency, boolean retest) { }

    private final List<Step> steps = new ArrayList<>();
    private final int minLevel;
    private final RandomGenerator random;

    private int stepIndex = 0;
    private ThresholdSearch search;
    private Trial currentTrial;
    private boolean lastWasCatch = false;

    private final List<HearingThreshold> results = new ArrayList<>();
    private final List<HearingThreshold> retests = new ArrayList<>();
    private int catchTrials = 0;
    private int falseAlarms = 0;

    public AudiometryProcedure(AudiogramMode mode, int minLevel, RandomGenerator random) {
        this.minLevel = minLevel;
        this.random = Objects.requireNonNull(random);

        for (Ear ear : List.of(Ear.RIGHT, Ear.LEFT)) {
            for (double f : mode.frequencies()) {
                steps.add(new Step(ear, f, false));
                // Re-test 1 kHz right after the high frequencies (before going down).
                if (mode.retest1k() && f == 16000.0) {
                    steps.add(new Step(ear, 1000.0, true));
                }
            }
        }
        search = newSearch();
    }

    public boolean isDone() {
        return stepIndex >= steps.size();
    }

    /** Fraction of completed ear/frequency steps, 0 to 1. */
    public double progress() {
        return (double) stepIndex / steps.size();
    }

    /** Ear being tested, or empty when done. */
    public Optional<Ear> currentEar() {
        return isDone() ? Optional.empty() : Optional.of(steps.get(stepIndex).ear());
    }

    public Trial nextTrial() {
        if (isDone()) throw new IllegalStateException("Test finished");
        if (currentTrial != null) throw new IllegalStateException("Respond to the current trial first");

        Step step = steps.get(stepIndex);
        boolean isCatch = !lastWasCatch && random.nextDouble() < CATCH_TRIAL_PROBABILITY;
        currentTrial = new Trial(step.ear(), step.frequency(), search.currentLevel(), isCatch);
        return currentTrial;
    }

    public void respond(boolean heard) {
        if (currentTrial == null) throw new IllegalStateException("No trial to respond to");
        Trial trial = currentTrial;
        currentTrial = null;
        lastWasCatch = trial.catchTrial();

        if (trial.catchTrial()) {
            catchTrials++;
            if (heard) falseAlarms++;
            return;
        }

        search.record(heard);
        if (search.isDone()) {
            Step step = steps.get(stepIndex);
            var threshold = new HearingThreshold(step.ear(), step.frequency(),
                    search.resultKind(), search.resultLevel());
            (step.retest() ? retests : results).add(threshold);

            stepIndex++;
            if (!isDone()) search = newSearch();
        }
    }

    /** Thresholds found so far (without 1 kHz re-tests). */
    public List<HearingThreshold> results() {
        return Collections.unmodifiableList(results);
    }

    /** 1 kHz re-test results (full test only). */
    public List<HearingThreshold> retests() {
        return Collections.unmodifiableList(retests);
    }

    public int catchTrials() {
        return catchTrials;
    }

    /** Number of "heard" responses to catch trials (no tone was played). */
    public int falseAlarms() {
        return falseAlarms;
    }

    /** Ears whose 1 kHz re-test differs from the first measurement by more than the tolerance. */
    public List<Ear> unreliableRetests() {
        var unreliable = new ArrayList<Ear>();
        for (HearingThreshold retest : retests) {
            results.stream()
                    .filter(r -> r.ear() == retest.ear() && r.frequency() == retest.frequency())
                    .findFirst()
                    .filter(first -> Math.abs(first.levelDbfs() - retest.levelDbfs()) > RETEST_TOLERANCE_DB)
                    .ifPresent(first -> unreliable.add(retest.ear()));
        }
        return unreliable;
    }

    private ThresholdSearch newSearch() {
        return new ThresholdSearch(START_LEVEL_DBFS, minLevel, MAX_LEVEL_DBFS);
    }
}
