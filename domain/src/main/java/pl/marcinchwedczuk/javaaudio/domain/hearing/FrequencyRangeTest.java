package pl.marcinchwedczuk.javaaudio.domain.hearing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Finds the highest audible frequency for each ear with a fixed-level sweep.
 * <p>
 * For each ear (right first) two sweeps are played:
 * <ol>
 *     <li>ascending from {@link #START_HZ} up - the listener presses when the tone
 *     disappears,</li>
 *     <li>descending from the max frequency - the listener presses when the tone
 *     appears.</li>
 * </ol>
 * Reaction time makes the ascending result too high and the descending one too low
 * by about the same amount, so their (geometric) mean is used as the estimate.
 * <p>
 * Time is passed in (nanoseconds), see {@link AudiometryRunner}.
 */
public final class FrequencyRangeTest {
    public static final double START_HZ = 4000;
    /** Highest frequency tested (if the output format allows it). */
    public static final double MAX_HZ = 22000;
    /** Sweep speed: 4 kHz to 22 kHz (~2.5 octaves) takes about 12 s. */
    public static final double OCTAVES_PER_SECOND = 0.2;
    public static final double PAUSE_SECONDS = 2.0;

    public static final int DEFAULT_LEVEL_DBFS = -30;
    public static final int MAX_LEVEL_DBFS = -20;

    /**
     * Highest frequency that can be played cleanly at the given sample rate:
     * below the converter's anti-aliasing filter, which starts at ~0.45 x sample rate.
     */
    public static double maxFrequencyFor(double sampleRate) {
        return Math.min(MAX_HZ, Math.floor(sampleRate * 0.45 / 100) * 100);
    }

    public enum Phase {
        ASCENDING("Press the button as soon as the tone disappears."),
        DESCENDING("Press the button as soon as you hear the tone.");

        private final String instruction;

        Phase(String instruction) {
            this.instruction = instruction;
        }

        public String instruction() {
            return instruction;
        }
    }

    /**
     * @param ascendingHz  frequency at which the tone disappeared
     *                     (= max frequency if it never did)
     * @param descendingHz frequency at which the tone appeared
     *                     (= start frequency if it never did)
     */
    public record Result(Ear ear, double ascendingHz, double descendingHz, boolean heardUpToMax) {
        /** Best estimate of the highest audible frequency. */
        public double estimateHz() {
            return Math.sqrt(ascendingHz * descendingHz);
        }
    }

    private record Sweep(Ear ear, Phase phase) { }

    private final TestTones tones;
    private final double maxHz;
    private final int levelDbfs;
    private final List<Sweep> sweeps = List.of(
            new Sweep(Ear.RIGHT, Phase.ASCENDING), new Sweep(Ear.RIGHT, Phase.DESCENDING),
            new Sweep(Ear.LEFT, Phase.ASCENDING), new Sweep(Ear.LEFT, Phase.DESCENDING));

    private int sweepIndex = -1;
    private boolean pausing;
    private long phaseStart;
    private Double ascendingHz;
    private final List<Result> results = new ArrayList<>();
    private boolean done = false;

    public FrequencyRangeTest(TestTones tones, double maxHz, int levelDbfs) {
        this.tones = Objects.requireNonNull(tones);
        this.maxHz = Math.min(maxHz, MAX_HZ);
        this.levelDbfs = Math.min(levelDbfs, MAX_LEVEL_DBFS);
        if (this.maxHz <= START_HZ) throw new IllegalArgumentException("maxHz too low");
    }

    public void start(long now) {
        if (sweepIndex >= 0) throw new IllegalStateException("Already started");
        sweepIndex = 0;
        pause(now);
    }

    public void tick(long now) {
        if (done || sweepIndex < 0) return;
        double elapsed = (now - phaseStart) / 1e9;

        if (pausing) {
            if (elapsed >= PAUSE_SECONDS) startSweep(now);
        } else if (elapsed >= sweepDurationSeconds()) {
            // Reached the end of the sweep without a press.
            Sweep sweep = sweeps.get(sweepIndex);
            record(now, sweep.phase() == Phase.ASCENDING ? maxHz : START_HZ);
        }
    }

    public void press(long now) {
        if (done || sweepIndex < 0 || pausing) return;
        record(now, frequencyAt(now));
    }

    public boolean isDone() {
        return done;
    }

    public double maxHz() {
        return maxHz;
    }

    /** Whether a tone is playing (false during pauses between sweeps). */
    public boolean isSweeping() {
        return !done && sweepIndex >= 0 && !pausing;
    }

    public Ear currentEar() {
        return done ? null : sweeps.get(Math.max(0, sweepIndex)).ear();
    }

    public Phase currentPhase() {
        return done ? null : sweeps.get(Math.max(0, sweepIndex)).phase();
    }

    public double progress() {
        return done ? 1.0 : Math.max(0, sweepIndex) / (double) sweeps.size();
    }

    public List<Result> results() {
        return Collections.unmodifiableList(results);
    }

    /** Frequency of the sweep at time {@code now} (as sent to the output). */
    public double frequencyAt(long now) {
        double elapsed = Math.clamp((now - phaseStart) / 1e9, 0, sweepDurationSeconds());
        double octaves = elapsed * OCTAVES_PER_SECOND;
        return sweeps.get(sweepIndex).phase() == Phase.ASCENDING
                ? START_HZ * Math.pow(2, octaves)
                : maxHz / Math.pow(2, octaves);
    }

    private double sweepDurationSeconds() {
        return Math.log(maxHz / START_HZ) / Math.log(2) / OCTAVES_PER_SECOND;
    }

    private void startSweep(long now) {
        Sweep sweep = sweeps.get(sweepIndex);
        pausing = false;
        phaseStart = now;
        if (sweep.phase() == Phase.ASCENDING) {
            tones.playSweep(sweep.ear(), START_HZ, maxHz, OCTAVES_PER_SECOND, levelDbfs);
        } else {
            tones.playSweep(sweep.ear(), maxHz, START_HZ, OCTAVES_PER_SECOND, levelDbfs);
        }
    }

    private void record(long now, double hz) {
        tones.stop();
        Sweep sweep = sweeps.get(sweepIndex);
        if (sweep.phase() == Phase.ASCENDING) {
            ascendingHz = hz;
        } else {
            results.add(new Result(sweep.ear(), ascendingHz, hz, ascendingHz >= maxHz));
            ascendingHz = null;
        }

        sweepIndex++;
        if (sweepIndex >= sweeps.size()) {
            done = true;
        } else {
            pause(now);
        }
    }

    private void pause(long now) {
        pausing = true;
        phaseStart = now;
    }
}
