package pl.marcinchwedczuk.javaaudio.domain.spectrum;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.javaaudio.domain.audio.StreamFormat;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SpectrumAnalyzerTest {
    private static final StreamFormat MONO_48K = new StreamFormat(48_000, 1, 16);

    @Test
    void full_scale_sine_reads_0_dbfs_at_its_frequency() {
        var analyzer = analyzer(4096, 20, MONO_48K);
        feed(analyzer, MONO_48K, 1.0, sine(1000, 1.0, 48_000, 48_000));

        List<SpectrumFrame> frames = analyzer.drain();
        SpectrumFrame last = frames.getLast();
        var peak = last.peak(20, 20_000);

        assertThat(peak.frequencyHz()).isCloseTo(1000, within(1.0));
        assertThat(peak.levelDb()).isCloseTo(0, within(0.5));
        // Far from the tone there is (almost) nothing: Hann sidelobes fall off quickly.
        assertThat(last.levelAt(5000)).isLessThan(-100);
    }

    @Test
    void quiet_sine_reads_its_level() {
        var analyzer = analyzer(8192, 10, MONO_48K);
        double amp = Math.pow(10, -60 / 20.0);
        feed(analyzer, MONO_48K, 1.0, sine(3000, amp, 48_000, 48_000));

        var peak = analyzer.drain().getLast().peak(20, 20_000);
        assertThat(peak.frequencyHz()).isCloseTo(3000, within(1.0));
        assertThat(peak.levelDb()).isCloseTo(-60, within(0.5));
    }

    @Test
    void produces_columns_at_requested_rate_once_buffer_is_full() {
        var analyzer = analyzer(4096, 50, MONO_48K);
        feed(analyzer, MONO_48K, 1.0, new float[48_000]);  // 1 s

        // 50 columns per second, minus the ones before the first 4096 samples arrived.
        assertThat(analyzer.drain()).hasSizeBetween(45, 50);
    }

    @Test
    void stereo_is_mixed_to_mono() {
        var stereo = new StreamFormat(96_000, 2, 24);
        var analyzer = analyzer(4096, 10, stereo);
        float[] mono = sine(15_000, 0.5, 96_000, 96_000);
        float[] interleaved = new float[mono.length * 2];
        for (int i = 0; i < mono.length; i++) { interleaved[2 * i] = mono[i]; interleaved[2 * i + 1] = mono[i]; }
        feed(analyzer, stereo, 1.0, interleaved);

        var frame = analyzer.drain().getLast();
        assertThat(frame.sampleRate()).isEqualTo(96_000);
        assertThat(frame.peak(20, 40_000).frequencyHz()).isCloseTo(15_000, within(3.0));
        assertThat(frame.peak(20, 40_000).levelDb()).isCloseTo(-6.02, within(0.5));
    }

    @Test
    void fft_size_change_takes_effect() {
        var analyzer = analyzer(1024, 20, MONO_48K);
        feed(analyzer, MONO_48K, 1.0, new float[10_000]);
        assertThat(analyzer.drain().getLast().fftSize()).isEqualTo(1024);

        analyzer.setSettings(new SpectrumAnalyzer.Settings(8192, 20));
        feed(analyzer, MONO_48K, 1.0, new float[20_000]);
        assertThat(analyzer.drain().getLast().fftSize()).isEqualTo(8192);
    }

    @Test
    void drops_oldest_frames_when_nobody_drains() {
        var analyzer = analyzer(64, 4000, MONO_48K);
        feed(analyzer, MONO_48K, 1.0, new float[48_000 * 2]);  // 8000 frames
        assertThat(analyzer.drain()).hasSize(SpectrumAnalyzer.MAX_QUEUED_FRAMES);
    }

    // ---------------------------------------------------------------

    private static SpectrumAnalyzer analyzer(int fft, double cps, StreamFormat format) {
        var a = new SpectrumAnalyzer(new SpectrumAnalyzer.Settings(fft, cps));
        a.prepare(format);
        return a;
    }

    private static void feed(SpectrumAnalyzer a, StreamFormat f, double unused, float[] samples) {
        int chunk = 256 * f.channels();
        for (int off = 0; off < samples.length; off += chunk) {
            a.consume(samples, off, Math.min(chunk, samples.length - off));
        }
    }

    private static float[] sine(double hz, double amp, int rate, int count) {
        float[] s = new float[count];
        for (int i = 0; i < count; i++) s[i] = (float) (amp * Math.sin(2 * Math.PI * hz * i / rate));
        return s;
    }
}
