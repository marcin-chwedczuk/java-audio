package pl.marcinchwedczuk.javaaudio.domain.hearing;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ThresholdSearchTest {
    private static final int START = -40, MIN = -110, MAX = -20;

    @Test
    void finds_threshold_of_consistent_listener() {
        for (int trueThreshold = -105; trueThreshold <= -20; trueThreshold++) {
            var search = new ThresholdSearch(START, MIN, MAX);
            while (!search.isDone()) {
                search.record(search.currentLevel() >= trueThreshold);
            }

            assertThat(search.resultKind()).isEqualTo(HearingThreshold.Kind.THRESHOLD);
            // Levels are on a 5 dB grid: result is the first grid level at or above the threshold.
            assertThat(search.resultLevel()).isBetween(trueThreshold, trueThreshold + 4);
        }
    }

    @Test
    void steps_down_10_and_up_5() {
        var search = new ThresholdSearch(START, MIN, MAX);

        search.record(true);
        assertThat(search.currentLevel()).isEqualTo(-50);
        search.record(false);
        assertThat(search.currentLevel()).isEqualTo(-45);
    }

    @Test
    void no_response_when_not_heard_at_max_level() {
        var search = new ThresholdSearch(START, MIN, MAX);
        while (!search.isDone()) search.record(false);

        assertThat(search.resultKind()).isEqualTo(HearingThreshold.Kind.NO_RESPONSE);
        assertThat(search.resultLevel()).isEqualTo(MAX);
    }

    @Test
    void below_range_when_heard_at_min_level() {
        var search = new ThresholdSearch(START, MIN, MAX);
        while (!search.isDone()) search.record(true);

        assertThat(search.resultKind()).isEqualTo(HearingThreshold.Kind.BELOW_RANGE);
        assertThat(search.resultLevel()).isEqualTo(MIN);
    }

    @Test
    void always_finishes_even_with_random_answers() {
        var random = new java.util.Random(1);
        for (int i = 0; i < 1000; i++) {
            var search = new ThresholdSearch(START, MIN, MAX);
            int n = 0;
            while (!search.isDone()) {
                search.record(random.nextBoolean());
                n++;
            }
            assertThat(n).isLessThanOrEqualTo(ThresholdSearch.MAX_PRESENTATIONS);
        }
    }
}
