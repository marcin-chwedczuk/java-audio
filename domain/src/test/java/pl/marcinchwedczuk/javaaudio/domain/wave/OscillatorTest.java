package pl.marcinchwedczuk.javaaudio.domain.wave;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class OscillatorTest {
    private static final int SAMPLE_RATE = 48_000;
    private static final int RAMP_SAMPLES = (int) Math.ceil(Oscillator.GAIN_RAMP_SECONDS * SAMPLE_RATE);

    private final Wavetable sine = Wavetable.of(WavePreset.SINE.shape());

    @Test
    void is_silent_until_gain_is_set() {
        var osc = new Oscillator(SAMPLE_RATE, sine, 440);

        float[] buffer = render(osc, 1000);

        assertThat(maxAbs(buffer, 0, buffer.length)).isZero();
        assertThat(osc.isSilent()).isTrue();
    }

    @Test
    void plays_at_requested_frequency() {
        var osc = new Oscillator(SAMPLE_RATE, sine, 1000);
        osc.setGain(1.0);

        float[] buffer = render(osc, SAMPLE_RATE);  // 1 second

        // A sine crosses zero upwards once per cycle.
        assertThat(countUpwardZeroCrossings(buffer)).isBetween(999, 1001);
    }

    @Test
    void gain_ramps_up_without_a_click() {
        var osc = new Oscillator(SAMPLE_RATE, Wavetable.of(WavePreset.SQUARE.shape()), 100);
        osc.setGain(1.0);

        float[] buffer = render(osc, RAMP_SAMPLES * 2);

        // Square wave is +-1, so the output follows the gain ramp.
        assertThat(Math.abs(buffer[0])).isLessThan(0.01f);
        assertThat(Math.abs(buffer[RAMP_SAMPLES / 2])).isCloseTo(0.5f, within(0.01f));
        assertThat(Math.abs(buffer[RAMP_SAMPLES + 10])).isEqualTo(1.0f);
    }

    @Test
    void stop_fades_out_and_becomes_silent() {
        var osc = new Oscillator(SAMPLE_RATE, sine, 440);
        osc.setGain(1.0);
        render(osc, RAMP_SAMPLES * 2);

        osc.setGain(0.0);
        assertThat(osc.isSilent()).isFalse();

        float[] buffer = render(osc, RAMP_SAMPLES * 2);

        assertThat(maxAbs(buffer, RAMP_SAMPLES + 1, buffer.length)).isZero();
        assertThat(osc.isSilent()).isTrue();
    }

    @Test
    void frequency_change_keeps_phase_continuous() {
        var osc = new Oscillator(SAMPLE_RATE, sine, 440);
        osc.setGain(1.0);
        render(osc, 1000);

        float[] before = render(osc, 1);
        osc.setFrequency(1000);
        float[] after = render(osc, 1);

        // Max change of a unit sine at 1000 Hz between samples is 2*pi*1000/48000 ~ 0.13.
        assertThat(Math.abs(after[0] - before[0])).isLessThan(0.14f);
    }

    @Test
    void new_wavetable_is_used_from_next_cycle() {
        Wavetable plusOne = Wavetable.of(WaveShape.of(Interpolation.LINEAR,
                new WavePoint(0, 1), new WavePoint(1, 1)));
        Wavetable minusOne = Wavetable.of(WaveShape.of(Interpolation.LINEAR,
                new WavePoint(0, -1), new WavePoint(1, -1)));

        // 100 Hz at 48 kHz = 480 samples per cycle.
        var osc = new Oscillator(SAMPLE_RATE, plusOne, 100);
        osc.setGain(1.0);
        render(osc, 480 + 100);  // past ramp, 100 samples into the 2nd cycle

        osc.setWavetable(minusOne);
        float[] buffer = render(osc, 480);

        // The rest of the current cycle (~380 samples) still uses the old table,
        // the new one starts with the next cycle. Allow a sample or two of
        // floating-point slack in where exactly the cycle wraps.
        for (int i = 0; i < 375; i++) assertThat(buffer[i]).isEqualTo(1.0f);
        for (int i = 385; i < 480; i++) assertThat(buffer[i]).isEqualTo(-1.0f);
    }

    @Test
    void new_wavetable_is_used_immediately_when_silent() {
        Wavetable minusOne = Wavetable.of(WaveShape.of(Interpolation.LINEAR,
                new WavePoint(0, -1), new WavePoint(1, -1)));
        var osc = new Oscillator(SAMPLE_RATE, sine, 1);
        render(osc, 10);

        osc.setWavetable(minusOne);
        render(osc, 1);
        osc.setGain(1.0);
        float[] buffer = render(osc, RAMP_SAMPLES + 2);

        assertThat(buffer[RAMP_SAMPLES + 1]).isEqualTo(-1.0f);
    }

    @Test
    void frequency_is_clamped_to_nyquist() {
        var osc = new Oscillator(SAMPLE_RATE, sine, 100_000);

        assertThat(osc.frequency()).isEqualTo(SAMPLE_RATE / 2.0);
    }

    // ------------------------------------------------------------------

    private static float[] render(Oscillator osc, int samples) {
        float[] buffer = new float[samples];
        osc.render(buffer, 0, samples);
        return buffer;
    }

    private static float maxAbs(float[] buffer, int from, int to) {
        float max = 0;
        for (int i = from; i < to; i++) max = Math.max(max, Math.abs(buffer[i]));
        return max;
    }

    private static int countUpwardZeroCrossings(float[] buffer) {
        int count = 0;
        for (int i = 1; i < buffer.length; i++) {
            if (buffer[i - 1] < 0 && buffer[i] >= 0) count++;
        }
        return count;
    }
}
