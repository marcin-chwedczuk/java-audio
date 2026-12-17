package pl.marcinchwedczuk.javaaudio.domain.hearing;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end tests of the audiometry: procedure + runner + a simulated listener,
 * in simulated time.
 */
class AudiometryRunnerTest {
    private static final long MS = 1_000_000L;
    private static final long REACTION = 400 * MS;

    /** Typical-ish shape: good mid frequencies, worse lows and highs; left ear 10 dB worse. */
    private static double threshold(Ear ear, double f) {
        double base = f <= 500 ? -70 : f <= 4000 ? -85 : f <= 8000 ? -75 : f <= 12000 ? -60 : -35;
        return ear == Ear.LEFT ? base + 10 : base;
    }

    @Test
    void finds_thresholds_of_simulated_listener() {
        var listener = new SimulatedListener(AudiometryRunnerTest::threshold);
        var procedure = new AudiometryProcedure(AudiogramMode.FULL, AudiometryProcedure.MIN_LEVEL_DBFS_24_BIT, new Random(7));
        var runner = new AudiometryRunner(procedure, listener, new Random(7));

        long end = simulate(runner, listener, true);

        assertThat(runner.isDone()).isTrue();
        List<HearingThreshold> results = procedure.results();
        assertThat(results).hasSize(2 * AudiogramMode.FULL.frequencies().size());
        for (HearingThreshold r : results) {
            double expected = threshold(r.ear(), r.frequency());
            if (expected > AudiometryProcedure.MAX_LEVEL_DBFS) {
                assertThat(r.kind()).isEqualTo(HearingThreshold.Kind.NO_RESPONSE);
            } else {
                assertThat(r.kind()).isEqualTo(HearingThreshold.Kind.THRESHOLD);
                assertThat((double) r.levelDbfs()).isBetween(expected, expected + 4.99);
            }
        }
        assertThat(procedure.falseAlarms()).isZero();
        assertThat(procedure.unreliableRetests()).isEmpty();
        assertThat(procedure.catchTrials()).isPositive();

        // Full test should take ~10-15 minutes with these timings.
        assertThat(end / 1e9 / 60).isBetween(5.0, 20.0);
    }

    @Test
    void tests_right_ear_first_and_only_one_ear_at_a_time() {
        var listener = new SimulatedListener(AudiometryRunnerTest::threshold);
        var procedure = new AudiometryProcedure(AudiogramMode.QUICK, AudiometryProcedure.MIN_LEVEL_DBFS_24_BIT, new Random(1));
        simulate(new AudiometryRunner(procedure, listener, new Random(1)), listener, true);

        assertThat(listener.bursts.getFirst().ear()).isEqualTo(Ear.RIGHT);
        int firstLeft = listener.bursts.indexOf(listener.bursts.stream().filter(b -> b.ear() == Ear.LEFT).findFirst().orElseThrow());
        assertThat(listener.bursts.subList(firstLeft, listener.bursts.size()))
                .allMatch(b -> b.ear() == Ear.LEFT);
    }

    @Test
    void never_plays_above_max_level() {
        var listener = new SimulatedListener((ear, f) -> 0.0);  // deaf listener
        var procedure = new AudiometryProcedure(AudiogramMode.QUICK, AudiometryProcedure.MIN_LEVEL_DBFS_24_BIT, new Random(1));
        simulate(new AudiometryRunner(procedure, listener, new Random(1)), listener, true);

        assertThat(listener.bursts).allMatch(b -> b.levelDbfs() <= AudiometryProcedure.MAX_LEVEL_DBFS);
        assertThat(procedure.results()).allMatch(r -> r.kind() == HearingThreshold.Kind.NO_RESPONSE);
    }

    @Test
    void listener_pressing_on_every_trial_gets_false_alarms() {
        var listener = new SimulatedListener(AudiometryRunnerTest::threshold);
        var procedure = new AudiometryProcedure(AudiogramMode.QUICK, AudiometryProcedure.MIN_LEVEL_DBFS_24_BIT, new Random(3));
        var runner = new AudiometryRunner(procedure, listener, new Random(3));

        simulate(runner, listener, false);  // presses after every trial start, tone or not

        assertThat(procedure.falseAlarms()).isEqualTo(procedure.catchTrials()).isPositive();
    }

    @Test
    void pause_between_tones_is_random() {
        var listener = new SimulatedListener(AudiometryRunnerTest::threshold);
        var procedure = new AudiometryProcedure(AudiogramMode.QUICK, AudiometryProcedure.MIN_LEVEL_DBFS_24_BIT, new Random(5));
        var runner = new AudiometryRunner(procedure, listener, new Random(5));
        runner.start(0);

        var starts = new java.util.ArrayList<Long>();
        int seen = 0;
        for (long t = 0; starts.size() < 10; t += 10 * MS) {
            runner.tick(t);
            if (listener.bursts.size() > seen) {
                seen = listener.bursts.size();
                starts.add(t);
            }
        }
        var gaps = new java.util.HashSet<Long>();
        for (int i = 1; i < starts.size(); i++) gaps.add((starts.get(i) - starts.get(i - 1)) / (100 * MS));
        assertThat(gaps.size()).isGreaterThan(3);
    }

    /**
     * Runs the test to the end with 10 ms ticks.
     *
     * @param honest if false, the listener presses on every trial (also catch trials)
     * @return simulated end time
     */
    private static long simulate(AudiometryRunner runner, SimulatedListener listener, boolean honest) {
        long now = 0;
        runner.start(now);
        long pressAt = -1;

        while (!runner.isDone() && now < 3_600_000 * MS) {
            now += 10 * MS;
            int burstsBefore = listener.bursts.size();
            boolean presentingBefore = isPresenting(runner);
            runner.tick(now);

            boolean newTrial = !presentingBefore && isPresenting(runner);
            if (newTrial) {
                boolean toneStarted = listener.bursts.size() > burstsBefore;
                boolean press = honest
                        ? toneStarted && listener.hears(listener.lastBurst().ear(), listener.lastBurst().frequency(), listener.lastBurst().levelDbfs())
                        : true;
                pressAt = press ? now + REACTION : -1;
            }
            if (pressAt >= 0 && now >= pressAt) {
                pressAt = -1;
                runner.press(now);
            }
        }
        return now;
    }

    private static boolean isPresenting(AudiometryRunner runner) {
        return runner.isAwaitingResponse();
    }
}
