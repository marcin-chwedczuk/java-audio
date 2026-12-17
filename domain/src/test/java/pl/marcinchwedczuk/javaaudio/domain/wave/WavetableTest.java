package pl.marcinchwedczuk.javaaudio.domain.wave;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class WavetableTest {
    @Test
    void samples_shape_at_equal_intervals() {
        Wavetable table = Wavetable.of(WavePreset.TRIANGLE.shape(), 8);

        assertThat(table.size()).isEqualTo(8);
        float[] expected = {0f, 0.5f, 1f, 0.5f, 0f, -0.5f, -1f, -0.5f};
        for (int i = 0; i < 8; i++) {
            assertThat(table.sample(i)).isCloseTo(expected[i], within(1e-6f));
        }
    }

    @Test
    void value_at_interpolates_and_wraps() {
        Wavetable table = Wavetable.of(WavePreset.TRIANGLE.shape(), 8);

        assertThat(table.valueAt(1.0 / 16)).isCloseTo(0.25, within(1e-6));
        // Between the last sample (-0.5) and the first one (0).
        assertThat(table.valueAt(15.0 / 16)).isCloseTo(-0.25, within(1e-6));
        assertThat(table.valueAt(1.0 + 1.0 / 16)).isCloseTo(0.25, within(1e-6));
    }

    @Test
    void default_size_table_matches_shape() {
        WaveShape sine = WavePreset.SINE.shape();
        Wavetable table = Wavetable.of(sine);

        for (int i = 0; i < 1000; i++) {
            double x = i / 1000.0;
            assertThat(table.valueAt(x)).isCloseTo(sine.valueAt(x), within(1e-4));
        }
    }
}
