package pl.marcinchwedczuk.javaaudio.gui.tools.scope;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevice;
import pl.marcinchwedczuk.javaaudio.domain.audio.StreamFormat;
import pl.marcinchwedczuk.javaaudio.domain.scope.TriggerMode;
import pl.marcinchwedczuk.javaaudio.gui.components.FakeAudioDevices;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.ManualTicker;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiDispatcher;
import pl.marcinchwedczuk.javaaudio.gui.tools.scope.OscilloscopeViewModel.Status;

import java.util.List;
import java.util.function.DoubleUnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class OscilloscopeViewModelTest {
    private final FakeAudioDevices devices = new FakeAudioDevices();
    private final ManualTicker ticker = new ManualTicker();
    private final OscilloscopeViewModel viewModel = new OscilloscopeViewModel(devices, UiDispatcher.IMMEDIATE, ticker);
    private long recorded = 0;

    @Test
    void does_not_record_until_run() {
        assertThat(devices.inputStreams).isEmpty();
        assertThat(viewModel.getStatus()).isEqualTo(Status.STOPPED);
        assertThat(viewModel.getFrame()).isNull();
    }

    @Test
    void run_shows_triggered_frames_and_measurements() {
        viewModel.toggleRunning();
        assertThat(viewModel.getStreamFormat()).isEqualTo("96 kHz, 24-bit, stereo");

        record(t -> 0.5 * Math.sin(2 * Math.PI * 440 * t), t -> 0.2 * Math.signum(Math.sin(2 * Math.PI * 1000 * t)), 0.5);

        assertThat(viewModel.getStatus()).isEqualTo(Status.TRIGGERED);
        var frame = viewModel.getFrame();
        assertThat(frame.valueAt(0, 0)).isCloseTo(0, within(0.002));

        var rows = viewModel.getMeasurements();
        assertThat(rows).extracting(OscilloscopeViewModel.MeasurementRow::channel).containsExactly("CH1", "CH2");
        assertThat(rows.get(0).frequency()).isEqualTo("440.00 Hz");
        assertThat(rows.get(0).period()).isEqualTo("2.273 ms");
        assertThat(rows.get(0).peakToPeak()).isEqualTo("1.0000 FS");
        assertThat(rows.get(1).frequency()).isEqualTo("1.000 kHz");
        assertThat(rows.get(1).duty()).isEqualTo("50.0 %");
    }

    @Test
    void stop_keeps_the_last_frame() {
        viewModel.toggleRunning();
        record(t -> 0.5 * Math.sin(2 * Math.PI * 440 * t), t -> 0, 0.3);
        var frame = viewModel.getFrame();

        viewModel.toggleRunning();

        assertThat(devices.lastInputStream().closed).isTrue();
        assertThat(viewModel.getStatus()).isEqualTo(Status.STOPPED);
        assertThat(viewModel.getFrame()).isSameAs(frame);
        assertThat(ticker.isRunning()).isFalse();
    }

    @Test
    void auto_mode_without_trigger_free_runs_and_normal_mode_waits() {
        viewModel.toggleRunning();
        viewModel.setTriggerLevel(0.5);
        record(t -> 0.1 * Math.sin(2 * Math.PI * 440 * t), t -> 0, 0.5);
        assertThat(viewModel.getStatus()).isEqualTo(Status.AUTO);

        viewModel.setTriggerMode(TriggerMode.NORMAL);
        record(t -> 0.1 * Math.sin(2 * Math.PI * 440 * t), t -> 0, 1.0);
        assertThat(viewModel.getStatus()).isEqualTo(Status.WAITING);
    }

    @Test
    void single_captures_the_next_event_and_stops() {
        viewModel.setTriggerLevel(0.3);
        viewModel.single();
        assertThat(viewModel.getStatus()).isEqualTo(Status.SINGLE_WAITING);

        record(t -> 0, t -> 0, 0.5);  // nothing yet
        assertThat(viewModel.isRunning()).isTrue();
        assertThat(viewModel.getFrame()).isNull();

        // A beep starts 0.6 s after arming.
        long beepStart = recorded + (long) (0.1 * 96_000);
        record(t -> t * 96_000 >= beepStart ? 0.5 * Math.sin(2 * Math.PI * 2000 * (t - beepStart / 96_000.0)) : 0,
               t -> 0, 0.5);

        assertThat(viewModel.getStatus()).isEqualTo(Status.SINGLE_CAPTURED);
        assertThat(viewModel.isRunning()).isFalse();
        var frame = viewModel.getFrame();
        assertThat(frame.triggered()).isTrue();
        // Before the trigger: silence (the beep has just started).
        assertThat(frame.valueAt(0, -0.002)).isEqualTo(0);
    }

    @Test
    void auto_set_fits_the_signal() {
        viewModel.setFsPerDiv(0.5);
        viewModel.setTimePerDiv(0.1);
        viewModel.toggleRunning();
        // At 100 ms/div the screen is 1 s long: record more than a screen.
        record(t -> 0.05 + 0.03 * Math.sin(2 * Math.PI * 250 * t), t -> 0.001 * Math.sin(2 * Math.PI * 99 * t), 1.5);

        viewModel.autoSet();

        assertThat(viewModel.getFsPerDiv()).isEqualTo(0.05);   // max 0.08 fits into 4 div * 0.05 * 0.9
        assertThat(viewModel.getTimePerDiv()).isEqualTo(2e-3);  // 3 periods = 12 ms -> 20 ms screen
        assertThat(viewModel.getTriggerLevel()).isCloseTo(0.05, within(0.001));
        assertThat(viewModel.getTriggerChannel()).isZero();
        assertThat(viewModel.getErrorMessage()).isEmpty();
    }

    @Test
    void auto_set_without_signal_explains() {
        viewModel.autoSet();
        assertThat(viewModel.getErrorMessage()).contains("no signal");
    }

    @Test
    void mono_input_disables_second_channel() {
        devices.supportedFormats = List.of(new StreamFormat(48_000, 1, 16));
        viewModel.setTriggerChannel(1);
        viewModel.toggleRunning();

        assertThat(viewModel.getChannelCount()).isEqualTo(1);
        assertThat(viewModel.getTriggerChannel()).isZero();
        assertThat(viewModel.isChannelVisible(1)).isFalse();
    }

    @Test
    void screen_readout_and_level_dragging() {
        viewModel.setTimePerDiv(1e-3);
        viewModel.setFsPerDiv(0.25);

        assertThat(viewModel.readout(0.75, 0.25)).isEqualTo("t = +2.500 ms, +0.500 FS");
        assertThat(viewModel.readout(0.5, 0.5)).isEqualTo("t = +0.0 µs, +0.000 FS");

        viewModel.setTriggerLevelFromScreen(0.125);
        assertThat(viewModel.getTriggerLevel()).isCloseTo(0.75, within(1e-9));
    }

    @Test
    void errors_and_silence_hint() {
        devices.busyDevice = AudioDevice.SYSTEM_DEFAULT;
        viewModel.toggleRunning();
        assertThat(viewModel.getErrorMessage()).contains("busy");

        devices.busyDevice = null;
        viewModel.toggleRunning();
        record(t -> 0, t -> 0, 2.5);
        assertThat(viewModel.getHint()).contains("Microphone");

        devices.lastInputStream().fail(new RuntimeException("unplugged"));
        assertThat(viewModel.isRunning()).isFalse();
        assertThat(viewModel.getErrorMessage()).contains("unplugged");
    }

    // ---------------------------------------------------------------

    /** Records stereo audio in UI-frame-sized chunks, ticking after each. */
    private void record(DoubleUnaryOperator left, DoubleUnaryOperator right, double seconds) {
        var input = devices.lastInputStream();
        double rate = input.format.sampleRate();
        int channels = input.format.channels();
        int chunk = (int) (rate / 60);
        long end = recorded + (long) (seconds * rate);
        while (recorded < end) {
            int n = (int) Math.min(chunk, end - recorded);
            float[] buf = new float[n * channels];
            for (int i = 0; i < n; i++) {
                double t = (recorded + i) / rate;
                buf[i * channels] = (float) left.applyAsDouble(t);
                if (channels == 2) buf[i * channels + 1] = (float) right.applyAsDouble(t);
            }
            input.record(buf);
            recorded += n;
            ticker.tick();
        }
    }
}
