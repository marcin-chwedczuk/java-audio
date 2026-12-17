package pl.marcinchwedczuk.javaaudio.domain.hearing;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class FrequencyRangeTestTest {
    private static final long MS = 1_000_000L;

    @Test
    void estimates_upper_limit_despite_reaction_time() {
        var tones = new SimulatedListener((ear, f) -> 0.0);
        var test = new FrequencyRangeTest(tones, 22_000, -30);
        double limitRight = 15_000, limitLeft = 12_000;

        simulate(test, ear -> ear == Ear.RIGHT ? limitRight : limitLeft, 300 * MS);

        assertThat(test.isDone()).isTrue();
        var right = test.results().get(0);
        var left = test.results().get(1);
        assertThat(right.ear()).isEqualTo(Ear.RIGHT);
        assertThat(left.ear()).isEqualTo(Ear.LEFT);

        // Reaction time biases each sweep in opposite directions...
        assertThat(right.ascendingHz()).isGreaterThan(limitRight);
        assertThat(right.descendingHz()).isLessThan(limitRight);
        // ...and the mean cancels it out.
        assertThat(right.estimateHz()).isCloseTo(limitRight, within(limitRight * 0.01));
        assertThat(left.estimateHz()).isCloseTo(limitLeft, within(limitLeft * 0.01));
        assertThat(right.heardUpToMax()).isFalse();
    }

    @Test
    void listener_hearing_everything_is_reported_as_heard_up_to_max() {
        var tones = new SimulatedListener((ear, f) -> 0.0);
        var test = new FrequencyRangeTest(tones, 20_000, -30);

        simulate(test, ear -> 1e9, 300 * MS);

        assertThat(test.results()).allSatisfy(r -> {
            assertThat(r.heardUpToMax()).isTrue();
            assertThat(r.ascendingHz()).isEqualTo(20_000);
        });
    }

    @Test
    void plays_ascending_then_descending_sweep_per_ear() {
        var tones = new SimulatedListener((ear, f) -> 0.0);
        var test = new FrequencyRangeTest(tones, 22_000, -30);

        simulate(test, ear -> 14_000.0, 300 * MS);

        assertThat(tones.sweeps).containsExactly(
                new SimulatedListener.SweepCall(Ear.RIGHT, 4000, 22_000),
                new SimulatedListener.SweepCall(Ear.RIGHT, 22_000, 4000),
                new SimulatedListener.SweepCall(Ear.LEFT, 4000, 22_000),
                new SimulatedListener.SweepCall(Ear.LEFT, 22_000, 4000));
    }

    @Test
    void max_frequency_is_limited_by_sample_rate() {
        assertThat(FrequencyRangeTest.maxFrequencyFor(96_000)).isEqualTo(22_000);
        assertThat(FrequencyRangeTest.maxFrequencyFor(48_000)).isEqualTo(21_600);
        assertThat(FrequencyRangeTest.maxFrequencyFor(44_100)).isEqualTo(19_800);
    }

    /** Listener presses {@code reaction} after the tone crosses their upper limit. */
    private static void simulate(FrequencyRangeTest test, java.util.function.ToDoubleFunction<Ear> limit, long reaction) {
        long now = 0;
        test.start(now);
        long pressAt = -1;
        boolean wasAudible = false;
        boolean wasSweeping = false;

        while (!test.isDone() && now < 600_000 * MS) {
            now += 5 * MS;
            test.tick(now);
            if (!test.isSweeping()) {
                wasSweeping = false;
                pressAt = -1;
                continue;
            }
            boolean audible = test.frequencyAt(now) <= limit.applyAsDouble(test.currentEar());
            if (!wasSweeping) {
                wasSweeping = true;
                wasAudible = audible;
            }
            boolean waitingFor = test.currentPhase() == FrequencyRangeTest.Phase.ASCENDING ? !audible : audible;
            if (pressAt < 0 && waitingFor && wasAudible != audible) {
                pressAt = now + reaction;
            }
            wasAudible = audible;
            if (pressAt >= 0 && now >= pressAt) {
                pressAt = -1;
                test.press(now);
            }
        }
    }
}
