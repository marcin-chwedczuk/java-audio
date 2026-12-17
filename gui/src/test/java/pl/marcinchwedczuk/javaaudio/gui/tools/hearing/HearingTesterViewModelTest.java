package pl.marcinchwedczuk.javaaudio.gui.tools.hearing;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevice;
import pl.marcinchwedczuk.javaaudio.domain.audio.StreamFormat;
import pl.marcinchwedczuk.javaaudio.domain.hearing.AudiometryProcedure;
import pl.marcinchwedczuk.javaaudio.domain.hearing.Ear;
import pl.marcinchwedczuk.javaaudio.domain.hearing.HearingThreshold;
import pl.marcinchwedczuk.javaaudio.gui.components.FakeAudioDevices;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.ManualTicker;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiDispatcher;
import pl.marcinchwedczuk.javaaudio.gui.tools.hearing.HearingTesterViewModel.Stage;
import pl.marcinchwedczuk.javaaudio.gui.tools.hearing.HearingTesterViewModel.TestType;

import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class HearingTesterViewModelTest {
    private static final long MS = 1_000_000L;

    private final FakeAudioDevices devices = new FakeAudioDevices();
    private final ManualTicker ticker = new ManualTicker();
    private long now = 0;
    private final HearingTesterViewModel viewModel = new HearingTesterViewModel(
            devices, UiDispatcher.IMMEDIATE, ticker, () -> now, new Random(11));

    @Test
    void starts_in_setup_with_instructions() {
        assertThat(viewModel.getStage()).isEqualTo(Stage.SETUP);
        assertThat(viewModel.getInstruction()).contains("wired headphones");
    }

    @Test
    void reference_tone_plays_1khz_in_both_ears_at_reference_level() {
        viewModel.toggleReference();

        assertThat(viewModel.isReferencePlaying()).isTrue();
        float[] audio = devices.lastStream().render(96_000);
        double expected = Math.pow(10, HearingTesterViewModel.REFERENCE_LEVEL_DBFS / 20.0);
        assertThat(peak(audio, Ear.LEFT)).isCloseTo(expected, within(expected * 0.01));
        assertThat(peak(audio, Ear.RIGHT)).isCloseTo(expected, within(expected * 0.01));

        viewModel.toggleReference();
        assertThat(viewModel.isReferencePlaying()).isFalse();
    }

    @Test
    void prefers_96khz_24bit_stereo_and_falls_back() {
        viewModel.toggleReference();
        assertThat(devices.lastStream().format).isEqualTo(new StreamFormat(96_000, 2, 24));
        assertThat(viewModel.getStreamFormat()).isEqualTo("96 kHz, 24-bit, stereo");
        viewModel.toggleReference();

        // Switching the device closes the stream; the next one may use another format.
        devices.supportedFormats = List.of(new StreamFormat(48_000, 2, 16));
        viewModel.outputDevice().setSelectedDevice(FakeAudioDevices.USB);
        viewModel.toggleReference();
        assertThat(devices.lastStream().format).isEqualTo(new StreamFormat(48_000, 2, 16));
    }

    @Test
    void shows_error_when_device_cannot_be_opened() {
        devices.busyDevice = AudioDevice.SYSTEM_DEFAULT;

        viewModel.start();

        assertThat(viewModel.getStage()).isEqualTo(Stage.SETUP);
        assertThat(viewModel.getErrorMessage()).contains("busy");
    }

    @Test
    void quick_audiogram_measures_thresholds_from_actual_audio() {
        // Right ear: -80 dBFS everywhere; left ear: -60 dBFS, deaf at 12 kHz.
        runAudiogram(TestType.QUICK_AUDIOGRAM, (ear, f) ->
                ear == Ear.RIGHT ? -80 : (f == 12000 ? 0 : -60));

        assertThat(viewModel.getStage()).isEqualTo(Stage.RESULTS);
        assertThat(viewModel.thresholds()).hasSize(12);
        assertThat(viewModel.thresholds().getFirst().ear()).isEqualTo(Ear.RIGHT);
        for (HearingThreshold t : viewModel.thresholds()) {
            if (t.ear() == Ear.RIGHT) {
                assertThat(t.levelDbfs()).isEqualTo(-80);
            } else if (t.frequency() == 12000) {
                assertThat(t.kind()).isEqualTo(HearingThreshold.Kind.NO_RESPONSE);
            } else {
                assertThat(t.levelDbfs()).isEqualTo(-60);
            }
        }
        assertThat(viewModel.getWarnings()).isEmpty();
        assertThat(ticker.isRunning()).isFalse();
        assertThat(devices.lastStream().closed).isTrue();
    }

    @Test
    void every_press_during_a_test_is_counted_for_feedback() {
        viewModel.respond();  // not running: ignored
        assertThat(viewModel.getRecordedPresses()).isZero();

        viewModel.start();
        viewModel.respond();  // between tones
        now += 2_000 * MS;
        viewModel.respond();

        assertThat(viewModel.getRecordedPresses()).isEqualTo(2);
    }

    @Test
    void abort_returns_to_setup_and_stops_ticking() {
        viewModel.start();
        assertThat(viewModel.getStage()).isEqualTo(Stage.RUNNING);
        assertThat(ticker.isRunning()).isTrue();

        viewModel.abort();

        assertThat(viewModel.getStage()).isEqualTo(Stage.SETUP);
        assertThat(ticker.isRunning()).isFalse();
    }

    @Test
    void frequency_range_test_finds_upper_limit() {
        viewModel.setTestType(TestType.FREQUENCY_RANGE);
        viewModel.start();
        var stream = devices.lastStream();
        double limit = 14_000;
        assertThat(viewModel.getRespondButtonText()).isEqualTo("It's gone");

        long pressAt = -1;
        boolean prevAudible = false;
        while (viewModel.getStage() == Stage.RUNNING && now < 600_000 * MS) {
            now += 10 * MS;
            ticker.tick();
            stream.render(960);  // 10 ms at 96 kHz
            // The listener hears the tone while it plays below their limit.
            var source = (pl.marcinchwedczuk.javaaudio.domain.hearing.TestToneSource) stream.source;
            boolean audible = !source.isIdle() && source.currentFrequency() <= limit;
            boolean ascending = viewModel.getRespondButtonText().equals("It's gone");
            boolean trigger = ascending ? (prevAudible && !audible && !source.isIdle()) : (!prevAudible && audible);
            if (trigger && pressAt < 0) pressAt = now + 300 * MS;
            prevAudible = audible;
            if (pressAt >= 0 && now >= pressAt) {
                pressAt = -1;
                viewModel.respond();
            }
        }

        assertThat(viewModel.getStage()).isEqualTo(Stage.RESULTS);
        assertThat(viewModel.rangeResults()).hasSize(2);
        assertThat(viewModel.rangeResults()).allSatisfy(r ->
                assertThat(r.estimateHz()).isCloseTo(limit, within(limit * 0.02)));
    }

    // ------------------------------------------------------------------

    /**
     * Runs an audiogram with a listener that "hears" a tone when the rendered audio
     * in an ear reaches their threshold, and presses 400 ms later.
     */
    private void runAudiogram(TestType type, java.util.function.ToDoubleBiFunction<Ear, Double> thresholdDbfs) {
        viewModel.setTestType(type);
        viewModel.start();
        var stream = devices.lastStream();
        var source = (pl.marcinchwedczuk.javaaudio.domain.hearing.TestToneSource) stream.source;

        long pressAt = -1;
        while (viewModel.getStage() == Stage.RUNNING && now < 3_600_000 * MS) {
            now += 10 * MS;
            ticker.tick();
            float[] audio = stream.render(960);
            if (pressAt < 0 && !source.isIdle()) {
                double f = source.currentFrequency();
                for (Ear ear : Ear.values()) {
                    double threshold = Math.pow(10, thresholdDbfs.applyAsDouble(ear, f) / 20.0);
                    if (peak(audio, ear) >= threshold * 0.999) {
                        pressAt = now + 400 * MS;
                    }
                }
            }
            if (pressAt >= 0 && now >= pressAt) {
                pressAt = -1;
                viewModel.respond();
            }
        }
    }

    private static double peak(float[] stereo, Ear ear) {
        double max = 0;
        for (int i = ear.channel(); i < stereo.length; i += 2) max = Math.max(max, Math.abs(stereo[i]));
        return max;
    }
}
