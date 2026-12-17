package pl.marcinchwedczuk.javaaudio.gui.tools.pitch;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevice;
import pl.marcinchwedczuk.javaaudio.domain.pitch.VoiceRange;
import pl.marcinchwedczuk.javaaudio.gui.components.FakeAudioDevices;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.ManualTicker;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiDispatcher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class VoicePitchViewModelTest {
    private static final int RATE = 48_000;

    private final FakeAudioDevices devices = new FakeAudioDevices();
    private final ManualTicker ticker = new ManualTicker();
    private final VoicePitchViewModel viewModel = new VoicePitchViewModel(devices, UiDispatcher.IMMEDIATE, ticker);
    private double phase = 0;

    @Test
    void does_not_record_until_started() {
        assertThat(devices.inputStreams).isEmpty();
        assertThat(viewModel.getPitchHz()).isNaN();
        assertThat(viewModel.getPitchText()).isEqualTo("-");
    }

    @Test
    void shows_pitch_note_and_range() {
        viewModel.start();

        speak(120, 1.0);
        assertThat(viewModel.getPitchHz()).isCloseTo(120, within(1.0));
        assertThat(viewModel.getPitchText()).isEqualTo("120 Hz");
        assertThat(viewModel.getNoteText()).isEqualTo("B2");
        assertThat(viewModel.getRange()).isEqualTo(VoiceRange.MALE);

        speak(160, 2.0);
        assertThat(viewModel.getRange()).isEqualTo(VoiceRange.ANDROGYNOUS);

        speak(210, 2.0);
        assertThat(viewModel.getPitchHz()).isCloseTo(210, within(1.5));
        assertThat(viewModel.getRange()).isEqualTo(VoiceRange.FEMALE);
        assertThat(viewModel.getInputLevel()).isGreaterThan(0.5);
    }

    @Test
    void meter_holds_in_short_pauses_and_clears_after_long_ones() {
        viewModel.start();
        speak(180, 1.0);

        silence(0.6);
        assertThat(viewModel.getPitchHz()).isCloseTo(180, within(1.0));

        silence(0.6);
        assertThat(viewModel.getPitchHz()).isNaN();
        assertThat(viewModel.getRange()).isNull();
    }

    @Test
    void session_statistics() {
        viewModel.start();
        speak(120, 1.0);
        silence(0.3);
        speak(200, 1.0);
        silence(0.3);  // also lets the throttled statistics refresh

        assertThat(viewModel.getVoicedTime()).isEqualTo("1.9 s");  // a few frames per phrase go to the median filter
        assertThat(viewModel.getShare(VoiceRange.MALE)).isCloseTo(0.5, within(0.03));
        assertThat(viewModel.getShare(VoiceRange.FEMALE)).isCloseTo(0.5, within(0.03));
        assertThat(viewModel.getShare(VoiceRange.ANDROGYNOUS)).isCloseTo(0, within(0.03));
        assertThat(viewModel.getSpread()).isEqualTo("120 - 200 Hz");

        viewModel.reset();
        assertThat(viewModel.getMedian()).isEqualTo("-");
        assertThat(viewModel.getVoicedTime()).isEqualTo("0.0 s");
        assertThat(viewModel.trace()).isEmpty();
    }

    @Test
    void trace_has_gaps_and_keeps_last_10_seconds() {
        viewModel.start();
        speak(150, 6.0);
        silence(1.0);
        speak(150, 6.0);

        var trace = viewModel.trace();
        assertThat(trace.getLast().timeSeconds() - trace.getFirst().timeSeconds()).isCloseTo(10, within(0.02));
        assertThat(trace).anyMatch(p -> Double.isNaN(p.hz()));
        assertThat(trace).filteredOn(p -> !Double.isNaN(p.hz()))
                .allSatisfy(p -> assertThat(p.hz()).isCloseTo(150, within(1.0)));
    }

    @Test
    void trace_time_continues_after_restart() {
        viewModel.start();
        speak(150, 1.0);
        double before = viewModel.traceNow();
        viewModel.toggleRunning();
        assertThat(viewModel.getPitchHz()).isNaN();

        viewModel.toggleRunning();
        speak(150, 0.5);
        assertThat(viewModel.traceNow()).isCloseTo(before + 0.5, within(0.02));
    }

    @Test
    void silence_shows_microphone_hint() {
        viewModel.start();
        devices.lastInputStream().record(new float[RATE * 3]);
        ticker.tick();
        assertThat(viewModel.getHint()).contains("Microphone");
    }

    @Test
    void errors() {
        devices.busyDevice = AudioDevice.SYSTEM_DEFAULT;
        viewModel.start();
        assertThat(viewModel.getErrorMessage()).contains("busy");

        devices.busyDevice = null;
        viewModel.start();
        devices.lastInputStream().fail(new RuntimeException("unplugged"));
        assertThat(viewModel.isRunning()).isFalse();
        assertThat(viewModel.getErrorMessage()).contains("unplugged");
        assertThat(ticker.isRunning()).isFalse();
    }

    // ---------------------------------------------------------------

    /** Records a voice-like sound (harmonics, louder 3rd-5th like a vowel) in 20 ms steps. */
    private void speak(double hz, double seconds) {
        var input = devices.lastInputStream();
        int chunk = RATE / 50;
        for (int done = 0; done < seconds * RATE; done += chunk) {
            float[] buf = new float[chunk];
            for (int i = 0; i < chunk; i++) {
                phase += 2 * Math.PI * hz / RATE;
                double v = 0;
                for (int k = 1; k * hz < 4000; k++) {
                    double formant = 1 + 3 * Math.exp(-Math.pow((k * hz - 700) / 250, 2));
                    v += formant / k * Math.sin(k * phase);
                }
                buf[i] = (float) (0.08 * v);
            }
            input.record(buf);
            ticker.tick();
        }
    }

    private void silence(double seconds) {
        var input = devices.lastInputStream();
        int chunk = RATE / 50;
        for (int done = 0; done < seconds * RATE; done += chunk) {
            input.record(new float[chunk]);
            ticker.tick();
        }
    }
}
