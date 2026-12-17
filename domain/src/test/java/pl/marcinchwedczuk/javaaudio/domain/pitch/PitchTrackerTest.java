package pl.marcinchwedczuk.javaaudio.domain.pitch;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.javaaudio.domain.audio.StreamFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PitchTrackerTest {
    @Test
    void tracks_pitch_every_10ms_at_48khz_stereo() {
        var tracker = new PitchTracker();
        tracker.prepare(new StreamFormat(48_000, 2, 24));
        assertThat(tracker.analysisRate()).isEqualTo(16_000);

        float[] mono = SyntheticVoice.steady(140, 1.0, 48_000);
        float[] stereo = new float[mono.length * 2];
        for (int i = 0; i < mono.length; i++) { stereo[2 * i] = mono[i]; stereo[2 * i + 1] = mono[i]; }
        for (int off = 0; off < stereo.length; off += 512) {
            tracker.consume(stereo, off, Math.min(512, stereo.length - off));
        }

        var samples = tracker.drain();
        // 100 per second minus the first ~42 ms needed to fill the window.
        assertThat(samples).hasSizeBetween(94, 100);
        assertThat(samples.getLast().timeSeconds()).isCloseTo(1.0, within(0.011));
        assertThat(samples).allSatisfy(s ->
                assertThat(s.estimate().frequencyHz()).isCloseTo(140, within(0.7)));
    }

    @Test
    void follows_a_glide() {
        var tracker = new PitchTracker();
        tracker.prepare(new StreamFormat(44_100, 1, 16));
        // 100 Hz -> 250 Hz over 1 s
        float[] x = SyntheticVoice.generate(t -> 100 * Math.pow(2.5, t), 1.0, 44_100, 0.3, 0, 0, 1);
        tracker.consume(x, 0, x.length);

        for (var s : tracker.drain()) {
            // Window centre lags the window end by about half the analysed span.
            double expectedLow = 100 * Math.pow(2.5, s.timeSeconds() - 0.06);
            double expectedHigh = 100 * Math.pow(2.5, s.timeSeconds());
            assertThat(s.estimate().frequencyHz()).isBetween(expectedLow * 0.99, expectedHigh * 1.01);
        }
    }
}
