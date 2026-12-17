package pl.marcinchwedczuk.javaaudio.domain.scope;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.javaaudio.domain.audio.StreamFormat;

import java.util.function.DoubleUnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class OscilloscopeTest {
    private static final double RATE = 96_000;
    private final ScopeInput input = new ScopeInput();
    private final Oscilloscope scope = new Oscilloscope(input);
    private long frames = 0;

    OscilloscopeTest() {
        input.prepare(new StreamFormat((float) RATE, 2, 24));
    }

    @Test
    void rising_trigger_puts_the_crossing_in_the_middle_with_subsample_accuracy() {
        // 1234.5 Hz does not divide the sample rate: crossings fall between samples.
        record(t -> 0.5 * Math.sin(2 * Math.PI * 1234.5 * t), t -> 0, 0.3);

        var frame = scope.poll(settings(0.01, TriggerMode.AUTO, TriggerEdge.RISING, 0.2));
        assertThat(frame).isNotNull();
        assertThat(frame.triggered()).isTrue();
        assertThat(frame.valueAt(0, 0)).isCloseTo(0.2, within(0.002));
        assertThat(frame.valueAt(0, 1e-5)).isGreaterThan(0.2);   // rising
        assertThat(frame.firstSampleTime()).isCloseTo(-0.005, within(5 / RATE));
    }

    @Test
    void consecutive_frames_show_the_same_phase() {
        DoubleUnaryOperator wave = t -> 0.4 * Math.sin(2 * Math.PI * 3001 * t) + 0.1 * Math.sin(2 * Math.PI * 9003 * t);
        var settings = settings(0.002, TriggerMode.AUTO, TriggerEdge.RISING, 0.0);
        double[] previous = null;
        for (int i = 0; i < 5; i++) {
            record(wave, t -> 0, 1 / 60.0);  // one UI frame of audio
            var frame = scope.poll(settings);
            double[] values = new double[20];
            for (int k = 0; k < 20; k++) values[k] = frame.valueAt(0, -0.0009 + k * 0.00009);
            if (previous != null) {
                for (int k = 0; k < 20; k++) assertThat(values[k]).isCloseTo(previous[k], within(0.01));
            }
            previous = values;
        }
    }

    @Test
    void falling_edge() {
        record(t -> 0.5 * Math.sin(2 * Math.PI * 500 * t), t -> 0, 0.3);

        var frame = scope.poll(settings(0.01, TriggerMode.NORMAL, TriggerEdge.FALLING, -0.1));
        assertThat(frame.valueAt(0, 0)).isCloseTo(-0.1, within(0.002));
        assertThat(frame.valueAt(0, 1e-5)).isLessThan(-0.1);
    }

    @Test
    void trigger_channel_can_be_the_second_one() {
        record(t -> 0, t -> 0.5 * Math.sin(2 * Math.PI * 700 * t), 0.3);

        var settings = new ScopeSettings(0.01, TriggerMode.NORMAL, TriggerEdge.RISING, 0.25, 1, 0.01);
        var frame = scope.poll(settings);
        assertThat(frame.triggered()).isTrue();
        assertThat(frame.valueAt(1, 0)).isCloseTo(0.25, within(0.002));
    }

    @Test
    void auto_mode_free_runs_without_trigger_and_normal_mode_waits() {
        record(t -> 0.01, t -> 0, 0.5);  // DC: never crosses 0.2

        var auto = scope.poll(settings(0.01, TriggerMode.AUTO, TriggerEdge.RISING, 0.2));
        assertThat(auto).isNotNull();
        assertThat(auto.triggered()).isFalse();

        assertThat(scope.poll(settings(0.01, TriggerMode.NORMAL, TriggerEdge.RISING, 0.2))).isNull();
    }

    @Test
    void normal_mode_returns_nothing_new_until_the_next_trigger() {
        // One pulse, then silence.
        record(t -> t > 0.1 && t < 0.11 ? 0.5 : 0, t -> 0, 0.3);
        var settings = settings(0.01, TriggerMode.NORMAL, TriggerEdge.RISING, 0.2);

        assertThat(scope.poll(settings)).isNotNull();
        record(t -> 0, t -> 0, 0.1);
        assertThat(scope.poll(settings)).isNull();
    }

    @Test
    void earliest_mode_finds_the_start_of_an_event() {
        // A 2 kHz beep starts at 0.1 s; the first crossing of 0.3 is in its first cycle.
        record(t -> t >= 0.1 ? 0.5 * Math.sin(2 * Math.PI * 2000 * (t - 0.1)) : 0, t -> 0, 0.3);

        var earliest = new ScopeSettings(0.01, TriggerMode.NORMAL, TriggerEdge.RISING, 0.3, 0, 0.01, true);
        var frame = scope.poll(earliest);
        assertThat(frame.valueAt(0, -0.0002)).isEqualTo(0);   // silence just before the trigger
        assertThat(frame.valueAt(0, 0)).isCloseTo(0.3, within(0.002));
    }

    @Test
    void noise_below_hysteresis_does_not_retrigger() {
        // Tiny ripple around the level: crosses it often, but never goes below level - hysteresis.
        record(t -> 0.2 + 0.001 * Math.sin(2 * Math.PI * 5000 * t), t -> 0, 0.3);
        assertThat(scope.poll(settings(0.01, TriggerMode.NORMAL, TriggerEdge.RISING, 0.2))).isNull();
    }

    @Test
    void measurements_of_sine_square_and_dc() {
        record(t -> 0.1 + 0.5 * Math.sin(2 * Math.PI * 440 * t),
               t -> (t * 1000 % 1.0) < 0.25 ? 0.3 : -0.3,   // 1 kHz, 25% duty
               0.5);
        var frame = scope.poll(settings(0.002, TriggerMode.AUTO, TriggerEdge.RISING, 0.1));

        var sine = frame.measurements().get(0);
        assertThat(sine.frequencyHz()).isCloseTo(440, within(0.05));
        assertThat(sine.peakToPeak()).isCloseTo(1.0, within(0.001));
        assertThat(sine.mean()).isCloseTo(0.1, within(0.002));
        assertThat(sine.dutyCycle()).isCloseTo(0.5, within(0.01));

        var square = frame.measurements().get(1);
        assertThat(square.frequencyHz()).isCloseTo(1000, within(0.5));
        assertThat(square.dutyCycle()).isCloseTo(0.25, within(0.01));
        assertThat(square.rms()).isCloseTo(0.3, within(0.001));
    }

    @Test
    void ring_copy_rejects_overwritten_data() {
        var ring = new SampleRing(1, 100, 1000);
        float[] data = new float[250];
        for (int i = 0; i < data.length; i++) data[i] = i;
        ring.write(data, 0, data.length);

        float[][] dest = new float[1][10];
        assertThat(ring.copy(100, 10, dest)).isFalse();
        assertThat(ring.copy(150, 10, dest)).isTrue();
        assertThat(dest[0][0]).isEqualTo(150f);
        assertThat(ring.copy(245, 10, dest)).isFalse();
    }

    // ---------------------------------------------------------------

    private static ScopeSettings settings(double window, TriggerMode mode, TriggerEdge edge, double level) {
        return new ScopeSettings(window, mode, edge, level, 0, 0.01);
    }

    private void record(DoubleUnaryOperator left, DoubleUnaryOperator right, double seconds) {
        int n = (int) (seconds * RATE);
        float[] buf = new float[512];
        int pos = 0;
        for (int i = 0; i < n; i++) {
            double t = (frames + i) / RATE;
            buf[pos++] = (float) left.applyAsDouble(t);
            buf[pos++] = (float) right.applyAsDouble(t);
            if (pos == buf.length) {
                input.consume(buf, 0, pos);
                pos = 0;
            }
        }
        if (pos > 0) input.consume(buf, 0, pos);
        frames += n;
    }
}
