package pl.marcinchwedczuk.javaaudio.domain.wave;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class WavePresetTest {
    @Test
    void all_presets_are_valid_and_within_range() {
        for (WavePreset preset : WavePreset.values()) {
            WaveShape shape = preset.shape();
            for (int i = 0; i < 1000; i++) {
                assertThat(shape.valueAt(i / 1000.0)).isBetween(-1.0, 1.0);
            }
        }
    }

    @Test
    void sine_is_close_to_true_sine() {
        WaveShape sine = WavePreset.SINE.shape();

        for (int i = 0; i < 1000; i++) {
            double x = i / 1000.0;
            assertThat(sine.valueAt(x)).isCloseTo(Math.sin(2 * Math.PI * x), within(0.003));
        }
    }

    @Test
    void triangle_is_in_phase_with_sine() {
        WaveShape triangle = WavePreset.TRIANGLE.shape();

        assertThat(triangle.valueAt(0.0)).isEqualTo(0.0);
        assertThat(triangle.valueAt(0.25)).isEqualTo(1.0);
        assertThat(triangle.valueAt(0.75)).isEqualTo(-1.0);
    }

    @Test
    void square_has_50_percent_duty_cycle() {
        WaveShape square = WavePreset.SQUARE.shape();

        int high = 0;
        for (int i = 0; i < 1000; i++) {
            if (square.valueAt(i / 1000.0) > 0) high++;
        }
        assertThat(high).isEqualTo(500);
    }

    @Test
    void sawtooth_rises_linearly() {
        WaveShape saw = WavePreset.SAWTOOTH.shape();

        assertThat(saw.valueAt(0.25)).isCloseTo(0.5, within(1e-12));
        assertThat(saw.valueAt(0.5)).isEqualTo(-1.0);
        assertThat(saw.valueAt(0.75)).isCloseTo(-0.5, within(1e-12));
    }
}
