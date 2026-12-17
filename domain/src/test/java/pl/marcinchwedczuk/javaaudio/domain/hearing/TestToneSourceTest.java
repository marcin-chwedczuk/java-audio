package pl.marcinchwedczuk.javaaudio.domain.hearing;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.javaaudio.domain.audio.StreamFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class TestToneSourceTest {
    private static final int RATE = 96_000;
    private final TestToneSource source = new TestToneSource();

    TestToneSourceTest() {
        source.prepare(new StreamFormat(RATE, 2, 24));
    }

    @Test
    void is_silent_and_idle_initially() {
        float[] buf = render(1000);

        assertThat(peak(buf, Ear.LEFT)).isZero();
        assertThat(peak(buf, Ear.RIGHT)).isZero();
        assertThat(source.isSilent()).isTrue();
    }

    @Test
    void burst_plays_only_in_selected_ear_at_requested_level() {
        source.playBurst(Ear.LEFT, 1000, -20);

        float[] buf = render((int) (TestToneSource.BURST_SECONDS * RATE) + 1000);

        assertThat(peak(buf, Ear.LEFT)).isCloseTo((float) Math.pow(10, -20 / 20.0), within(1e-3f));
        assertThat(peak(buf, Ear.RIGHT)).isZero();
    }

    @Test
    void burst_starts_with_a_ramp_and_ends_by_itself() {
        source.playBurst(Ear.RIGHT, 1000, -6);

        float[] buf = render((int) (TestToneSource.BURST_SECONDS * RATE) + 1000);

        // First 1 ms is well inside the 25 ms ramp: much quieter than full level.
        float earlyPeak = 0;
        for (int f = 0; f < RATE / 1000; f++) earlyPeak = Math.max(earlyPeak, Math.abs(buf[2 * f + 1]));
        assertThat(earlyPeak).isLessThan(0.01f);

        // Silence in the pause between the 1st and the 2nd pulse.
        int pauseMid = (int) ((TestToneSource.BURST_PULSE_SECONDS + TestToneSource.BURST_PAUSE_SECONDS / 2) * RATE);
        assertThat(buf[2 * pauseMid + 1]).isZero();

        assertThat(source.isIdle()).isTrue();
        assertThat(source.isSilent()).isTrue();
    }

    @Test
    void steady_tone_has_requested_frequency_in_both_ears() {
        source.playSteady(null, 1000, -10);

        float[] buf = render(RATE);  // 1 second

        assertThat(upwardZeroCrossings(buf, Ear.LEFT)).isBetween(999, 1001);
        assertThat(upwardZeroCrossings(buf, Ear.RIGHT)).isBetween(999, 1001);
        assertThat(source.currentFrequency()).isEqualTo(1000);
    }

    @Test
    void sweep_reaches_target_frequency() {
        source.playSweep(Ear.RIGHT, 1000, 2000, 1.0, -10);  // 1 octave in 1 s

        render(RATE / 2);
        assertThat(source.currentFrequency()).isCloseTo(1000 * Math.sqrt(2), within(5.0));

        render(RATE);
        assertThat(source.isIdle()).isTrue();
    }

    @Test
    void stop_fades_out() {
        source.playSteady(Ear.LEFT, 1000, -6);
        render(RATE / 10);

        source.stop();
        float[] buf = render(RATE / 10);

        // Fade-out takes RAMP_SECONDS; after that: silence.
        int afterRamp = (int) (TestToneSource.RAMP_SECONDS * RATE) + 2;
        float maxAfter = 0;
        for (int f = afterRamp; f < buf.length / 2; f++) maxAfter = Math.max(maxAfter, Math.abs(buf[2 * f]));
        assertThat(maxAfter).isZero();
        // ...but not an instant cut: the first samples still have signal.
        assertThat(peakOfFirstFrames(buf, Ear.LEFT, 200)).isGreaterThan(0.1f);
        assertThat(source.isSilent()).isTrue();
    }

    @Test
    void new_tone_replaces_current_one_after_fade_out() {
        source.playSteady(Ear.LEFT, 1000, -6);
        render(RATE / 10);

        source.playSteady(Ear.RIGHT, 1000, -6);
        float[] buf = render(RATE / 10);

        assertThat(peakOfFirstFrames(buf, Ear.LEFT, 100)).isGreaterThan(0f);
        assertThat(peak(buf, Ear.RIGHT)).isGreaterThan(0.4f);
    }

    @Test
    void level_is_capped_for_safety() {
        source.playSteady(Ear.LEFT, 1000, +10);

        float[] buf = render(RATE / 10);

        assertThat(peak(buf, Ear.LEFT)).isLessThanOrEqualTo((float) Levels.amplitude(Levels.ABSOLUTE_MAX_DBFS) + 1e-6f);
    }

    // ------------------------------------------------------------------

    private float[] render(int frames) {
        float[] buf = new float[frames * 2];
        // Render in audio-sized chunks, like the stream does.
        for (int off = 0; off < buf.length; off += 512) {
            source.render(buf, off, Math.min(512, buf.length - off));
        }
        return buf;
    }

    private static float peak(float[] buf, Ear ear) {
        return peakOfFirstFrames(buf, ear, buf.length / 2);
    }

    private static float peakOfFirstFrames(float[] buf, Ear ear, int frames) {
        float max = 0;
        for (int f = 0; f < frames; f++) max = Math.max(max, Math.abs(buf[2 * f + ear.channel()]));
        return max;
    }

    private static int upwardZeroCrossings(float[] buf, Ear ear) {
        int count = 0;
        for (int f = 1; f < buf.length / 2; f++) {
            if (buf[2 * (f - 1) + ear.channel()] < 0 && buf[2 * f + ear.channel()] >= 0) count++;
        }
        return count;
    }
}
