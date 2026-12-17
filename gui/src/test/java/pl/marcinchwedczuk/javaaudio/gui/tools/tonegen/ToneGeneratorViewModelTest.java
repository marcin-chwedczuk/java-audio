package pl.marcinchwedczuk.javaaudio.gui.tools.tonegen;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevice;
import pl.marcinchwedczuk.javaaudio.domain.wave.Interpolation;
import pl.marcinchwedczuk.javaaudio.domain.wave.Oscillator;
import pl.marcinchwedczuk.javaaudio.domain.wave.WavePoint;
import pl.marcinchwedczuk.javaaudio.domain.wave.WavePreset;
import pl.marcinchwedczuk.javaaudio.gui.components.FakeAudioDevices;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiDispatcher;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.marcinchwedczuk.javaaudio.gui.components.FakeAudioDevices.USB;

class ToneGeneratorViewModelTest {
    private final FakeAudioDevices devices = new FakeAudioDevices();
    private final ToneGeneratorViewModel viewModel = new ToneGeneratorViewModel(devices, UiDispatcher.IMMEDIATE);

    @Nested
    class Editing {
        @Test
        void starts_with_sine_preset() {
            assertThat(viewModel.getPreset()).isEqualTo(WavePreset.SINE);
            assertThat(viewModel.getShape()).isEqualTo(WavePreset.SINE.shape());
            assertThat(viewModel.getInterpolation()).isEqualTo(Interpolation.SMOOTH);
        }

        @Test
        void selecting_preset_replaces_shape_and_interpolation() {
            viewModel.setPreset(WavePreset.SQUARE);

            assertThat(viewModel.getShape()).isEqualTo(WavePreset.SQUARE.shape());
            assertThat(viewModel.getInterpolation()).isEqualTo(Interpolation.LINEAR);
        }

        @Test
        void editing_a_point_makes_wave_custom() {
            viewModel.movePoint(3, 0.25, 0.5);

            assertThat(viewModel.getPreset()).isNull();
            assertThat(viewModel.getShape().point(3)).isEqualTo(new WavePoint(0.25, 0.5));
        }

        @Test
        void changing_interpolation_updates_shape_and_makes_wave_custom() {
            viewModel.setInterpolation(Interpolation.STEP);

            assertThat(viewModel.getShape().interpolation()).isEqualTo(Interpolation.STEP);
            assertThat(viewModel.getPreset()).isNull();
        }

        @Test
        void selecting_preset_again_after_edit_restores_it() {
            viewModel.movePoint(3, 0.25, 0.5);

            viewModel.setPreset(WavePreset.SINE);

            assertThat(viewModel.getShape()).isEqualTo(WavePreset.SINE.shape());
        }

        @Test
        void add_point_returns_its_index() {
            viewModel.setPreset(WavePreset.TRIANGLE);

            int index = viewModel.addPoint(0.5, 0.3);

            assertThat(index).isEqualTo(2);
            assertThat(viewModel.getShape().point(2)).isEqualTo(new WavePoint(0.5, 0.3));
            assertThat(viewModel.getPreset()).isNull();
        }

        @Test
        void endpoints_cannot_be_removed() {
            int count = viewModel.getShape().pointCount();

            assertThat(viewModel.removePoint(0)).isFalse();
            assertThat(viewModel.removePoint(1)).isTrue();

            assertThat(viewModel.getShape().pointCount()).isEqualTo(count - 1);
        }

        @Test
        void moving_point_to_same_place_keeps_preset() {
            WavePoint p = viewModel.getShape().point(2);

            viewModel.movePoint(2, p.x(), p.y());

            assertThat(viewModel.getPreset()).isEqualTo(WavePreset.SINE);
        }
    }

    @Nested
    class Parameters {
        @Test
        void frequency_is_clamped() {
            viewModel.setFrequency(5);
            assertThat(viewModel.getFrequency()).isEqualTo(ToneGeneratorViewModel.MIN_FREQUENCY);

            viewModel.setFrequency(50_000);
            assertThat(viewModel.getFrequency()).isEqualTo(ToneGeneratorViewModel.MAX_FREQUENCY);
        }

        @Test
        void volume_is_clamped() {
            viewModel.setVolume(2);
            assertThat(viewModel.getVolume()).isEqualTo(1.0);

            viewModel.setVolume(-1);
            assertThat(viewModel.getVolume()).isEqualTo(0.0);
        }
    }

    @Nested
    class Playback {
        @Test
        void play_opens_stream_on_selected_device_with_current_settings() {
            viewModel.outputDevice().setSelectedDevice(USB);
            viewModel.setFrequency(1000);
            viewModel.setVolume(0.5);

            viewModel.play();

            assertThat(viewModel.isPlaying()).isTrue();
            assertThat(devices.lastStream().device).isEqualTo(USB);
            var osc = (Oscillator) devices.lastStream().source;
            assertThat(osc.frequency()).isEqualTo(1000);
            assertThat(osc.targetGain()).isEqualTo(0.5);
        }

        @Test
        void stop_fades_out_and_closes_stream() {
            viewModel.play();
            var stream = devices.lastStream();

            viewModel.stop();

            assertThat(viewModel.isPlaying()).isFalse();
            assertThat(stream.closed).isTrue();
            assertThat(((Oscillator) stream.source).targetGain()).isZero();
        }

        @Test
        void toggle_play_starts_and_stops() {
            viewModel.togglePlay();
            assertThat(viewModel.isPlaying()).isTrue();

            viewModel.togglePlay();
            assertThat(viewModel.isPlaying()).isFalse();
        }

        @Test
        void every_play_uses_a_new_oscillator() {
            viewModel.play();
            viewModel.stop();
            viewModel.play();

            assertThat(devices.streams).hasSize(2);
            assertThat(devices.streams.get(0).source).isNotSameAs(devices.streams.get(1).source);
        }

        @Test
        void changes_while_playing_reach_the_oscillator() {
            viewModel.play();
            var osc = (Oscillator) devices.lastStream().source;

            viewModel.setFrequency(220);
            viewModel.setVolume(0.8);

            assertThat(osc.frequency()).isEqualTo(220);
            assertThat(osc.targetGain()).isEqualTo(0.8);
        }

        @Test
        void wave_edits_while_playing_change_the_sound() {
            viewModel.setPreset(WavePreset.SQUARE);
            viewModel.setVolume(1.0);
            viewModel.play();
            var stream = devices.lastStream();
            stream.render(48_000);  // let the gain ramp finish

            // Flat wave at +1: only the endpoints, moved to the top.
            viewModel.setPreset(WavePreset.TRIANGLE);
            for (int i = viewModel.getShape().pointCount() - 2; i > 0; i--) {
                viewModel.removePoint(i);
            }
            viewModel.movePoint(0, 0, 1.0);
            float[] samples = stream.render(48_000);

            // After the current cycle ends, the output is constant +1.
            assertThat(samples[samples.length - 1]).isEqualTo(1.0f);
            assertThat(samples[samples.length / 2]).isEqualTo(1.0f);
        }

        @Test
        void busy_device_shows_error_and_does_not_play() {
            devices.busyDevice = AudioDevice.SYSTEM_DEFAULT;

            viewModel.play();

            assertThat(viewModel.isPlaying()).isFalse();
            assertThat(viewModel.getErrorMessage()).contains("busy");
        }

        @Test
        void error_is_cleared_on_next_successful_play() {
            devices.busyDevice = AudioDevice.SYSTEM_DEFAULT;
            viewModel.play();

            devices.busyDevice = null;
            viewModel.play();

            assertThat(viewModel.getErrorMessage()).isEmpty();
        }

        @Test
        void failure_during_playback_stops_and_shows_error() {
            viewModel.play();

            devices.lastStream().fail(new RuntimeException("device unplugged"));

            assertThat(viewModel.isPlaying()).isFalse();
            assertThat(viewModel.getErrorMessage()).contains("device unplugged");
        }

        @Test
        void failure_of_an_old_stream_is_ignored() {
            viewModel.play();
            var oldStream = devices.lastStream();
            viewModel.stop();
            viewModel.play();

            oldStream.fail(new RuntimeException("old"));

            assertThat(viewModel.isPlaying()).isTrue();
            assertThat(viewModel.getErrorMessage()).isEmpty();
        }

        @Test
        void changing_device_while_playing_moves_playback() {
            viewModel.play();
            var first = devices.lastStream();

            viewModel.outputDevice().setSelectedDevice(USB);

            assertThat(first.closed).isTrue();
            assertThat(devices.lastStream().device).isEqualTo(USB);
            assertThat(viewModel.isPlaying()).isTrue();
        }

        @Test
        void close_stops_playback() {
            viewModel.play();

            viewModel.close();

            assertThat(devices.lastStream().closed).isTrue();
            assertThat(viewModel.isPlaying()).isFalse();
        }
    }
}
