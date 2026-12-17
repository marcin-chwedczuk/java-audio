package pl.marcinchwedczuk.javaaudio.domain.spectrum;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.javaaudio.domain.spectrum.FrequencyAxis.Scale;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class FrequencyAxisTest {
    @Test
    void log_axis_gives_each_octave_the_same_space() {
        var axis = new FrequencyAxis(Scale.LOG, 20_480);
        double octave1 = axis.toPosition(200) - axis.toPosition(100);
        double octave2 = axis.toPosition(8000) - axis.toPosition(4000);
        assertThat(octave1).isCloseTo(octave2, within(1e-12));
        assertThat(axis.toPosition(20)).isZero();
        assertThat(axis.toPosition(20_480)).isCloseTo(1, within(1e-12));
        assertThat(axis.toFrequency(axis.toPosition(1234))).isCloseTo(1234, within(1e-9));
    }

    @Test
    void linear_axis_starts_at_zero() {
        var axis = new FrequencyAxis(Scale.LINEAR, 24_000);
        assertThat(axis.toPosition(12_000)).isCloseTo(0.5, within(1e-12));
        assertThat(axis.toFrequency(0.25)).isCloseTo(6000, within(1e-9));
    }

    @Test
    void resample_keeps_narrow_peaks_on_both_scales() {
        int n = 4096;
        double[] levels = new double[n / 2 + 1];
        Arrays.fill(levels, -120);
        int bin = (int) Math.round(15_000 / (48_000.0 / n));
        levels[bin] = 0;  // one bin only
        var frame = new SpectrumFrame(48_000, n, levels);

        for (Scale scale : Scale.values()) {
            double[] rows = new FrequencyAxis(scale, 24_000).resample(frame, 200);
            assertThat(Arrays.stream(rows).max().orElseThrow()).as(scale.name()).isEqualTo(0);
        }
    }

    @Test
    void ticks_are_round_numbers() {
        assertThat(new FrequencyAxis(Scale.LOG, 24_000).ticks())
                .containsSequence(20.0, 50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0, 10_000.0, 20_000.0);
        assertThat(new FrequencyAxis(Scale.LINEAR, 24_000).ticks())
                .startsWith(0.0, 5000.0, 10_000.0);
    }
}
