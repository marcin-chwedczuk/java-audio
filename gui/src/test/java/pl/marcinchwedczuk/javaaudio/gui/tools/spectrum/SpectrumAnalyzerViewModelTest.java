package pl.marcinchwedczuk.javaaudio.gui.tools.spectrum;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevice;
import pl.marcinchwedczuk.javaaudio.domain.audio.StreamFormat;
import pl.marcinchwedczuk.javaaudio.domain.spectrum.FrequencyAxis;
import pl.marcinchwedczuk.javaaudio.gui.components.FakeAudioDevices;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.ManualTicker;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiDispatcher;
import pl.marcinchwedczuk.javaaudio.gui.tools.spectrum.SpectrumAnalyzerViewModel.Speed;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SpectrumAnalyzerViewModelTest {
    private final FakeAudioDevices devices = new FakeAudioDevices();
    private final ManualTicker ticker = new ManualTicker();
    private final SpectrumAnalyzerViewModel viewModel =
            new SpectrumAnalyzerViewModel(devices, UiDispatcher.IMMEDIATE, ticker);

    @Test
    void does_not_record_until_started() {
        assertThat(devices.inputStreams).isEmpty();
        assertThat(viewModel.isRunning()).isFalse();
        assertThat(viewModel.inputDevice().devices()).contains(FakeAudioDevices.MICROPHONE);
    }

    @Test
    void start_records_and_shows_the_peak_of_a_tone() {
        viewModel.start();
        var input = devices.lastInputStream();
        assertThat(viewModel.isRunning()).isTrue();
        assertThat(viewModel.getStreamFormat()).isEqualTo("48 kHz, 24-bit, mono");

        input.recordSine(440, 0.5, 1.0);
        ticker.tick();

        assertThat(viewModel.history().size()).isGreaterThan(30);
        assertThat(viewModel.getFramesAdded()).isEqualTo(viewModel.history().size());
        assertThat(viewModel.getPeak()).isEqualTo("Peak: 440.0 Hz, -6.0 dBFS");
    }

    @Test
    void stop_closes_the_input() {
        viewModel.start();
        viewModel.toggleRunning();

        assertThat(devices.lastInputStream().closed).isTrue();
        assertThat(viewModel.isRunning()).isFalse();
        assertThat(ticker.isRunning()).isFalse();
    }

    @Test
    void max_frequency_follows_input_sample_rate() {
        devices.supportedFormats = List.of(new StreamFormat(44_100, 2, 16));
        viewModel.start();

        assertThat(viewModel.getMaxFrequencyHz()).isEqualTo(22_050);
        assertThat(viewModel.frequencyAxis().maxHz()).isEqualTo(22_050);
    }

    @Test
    void shows_error_when_input_cannot_be_opened() {
        devices.busyDevice = AudioDevice.SYSTEM_DEFAULT;
        viewModel.start();

        assertThat(viewModel.isRunning()).isFalse();
        assertThat(viewModel.getErrorMessage()).contains("busy");
    }

    @Test
    void recording_failure_stops_and_reports() {
        viewModel.start();
        devices.lastInputStream().fail(new RuntimeException("unplugged"));

        assertThat(viewModel.isRunning()).isFalse();
        assertThat(viewModel.getErrorMessage()).contains("unplugged");
    }

    @Test
    void changing_device_while_running_moves_recording() {
        viewModel.start();
        var first = devices.lastInputStream();

        viewModel.inputDevice().setSelectedDevice(FakeAudioDevices.MICROPHONE);

        assertThat(first.closed).isTrue();
        assertThat(devices.lastInputStream().device).isEqualTo(FakeAudioDevices.MICROPHONE);
        assertThat(viewModel.isRunning()).isTrue();
    }

    @Test
    void pause_freezes_the_history() {
        viewModel.start();
        var input = devices.lastInputStream();
        input.recordSine(1000, 0.1, 0.5);
        ticker.tick();
        int before = viewModel.history().size();

        viewModel.setPaused(true);
        input.recordSine(1000, 0.1, 0.5);
        ticker.tick();

        assertThat(viewModel.history().size()).isEqualTo(before);
    }

    @Test
    void digital_silence_shows_microphone_permission_hint() {
        viewModel.start();
        var input = devices.lastInputStream();

        input.record(new float[48_000 * 3]);
        ticker.tick();
        assertThat(viewModel.getHint()).contains("Microphone");

        input.recordSine(1000, 0.001, 0.5);
        ticker.tick();
        assertThat(viewModel.getHint()).isEmpty();
    }

    @Test
    void speed_change_starts_a_new_picture() {
        viewModel.start();
        devices.lastInputStream().recordSine(1000, 0.1, 0.5);
        ticker.tick();
        long resets = viewModel.historyResetsProperty().get();

        viewModel.setSpeed(Speed.FAST);

        assertThat(viewModel.history().isEmpty()).isTrue();
        assertThat(viewModel.historyResetsProperty().get()).isEqualTo(resets + 1);
    }

    @Test
    void floor_and_ceiling_keep_a_minimum_distance() {
        viewModel.setCeilingDb(-50);
        viewModel.setFloorDb(-40);

        assertThat(viewModel.getFloorDb()).isEqualTo(-40);
        assertThat(viewModel.getCeilingDb()).isEqualTo(-40 + SpectrumAnalyzerViewModel.MIN_RANGE_DB);

        viewModel.setCeilingDb(-150);
        assertThat(viewModel.getCeilingDb()).isEqualTo(-140);
        assertThat(viewModel.getFloorDb()).isEqualTo(-160);
    }

    @Test
    void readout_gives_frequency_level_and_age() {
        viewModel.setScale(FrequencyAxis.Scale.LINEAR);
        viewModel.start();
        devices.lastInputStream().recordSine(6000, 1.0, 1.0);
        ticker.tick();

        double position = viewModel.frequencyAxis().toPosition(6000);
        assertThat(viewModel.readout(0, position)).startsWith("6.00 kHz, -0.");
        assertThat(viewModel.readout(10, position)).endsWith("0.20 s ago");
        assertThat(viewModel.readout(100_000, position)).isEqualTo("6.00 kHz, 2000.00 s ago");
    }

    @Test
    void resolution_reflects_fft_size() {
        viewModel.setFftSize(4096);
        assertThat(viewModel.getResolution()).isEqualTo("11.7 Hz, 85 ms");
        assertThat(viewModel.normalize(viewModel.getFloorDb())).isCloseTo(0, within(1e-12));
    }
}
