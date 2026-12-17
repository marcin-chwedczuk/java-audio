package pl.marcinchwedczuk.javaaudio.domain.pitch;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PitchSmootherTest {
    private final PitchSmoother smoother = new PitchSmoother();
    private double time = 0;

    @Test
    void needs_a_few_voiced_frames_before_showing() {
        voiced(200);
        voiced(200);
        assertThat(smoother.displayHz()).isNaN();
        voiced(200);
        assertThat(smoother.displayHz()).isCloseTo(200, within(1e-9));
    }

    @Test
    void ignores_single_octave_error() {
        for (int i = 0; i < 10; i++) voiced(150);
        double filtered = voiced(300);   // octave jump in one frame
        assertThat(filtered).isCloseTo(150, within(1e-9));
        assertThat(smoother.displayHz()).isCloseTo(150, within(1e-9));
    }

    @Test
    void holds_value_in_short_pauses_and_clears_after_long_ones() {
        for (int i = 0; i < 20; i++) voiced(180);

        for (int i = 0; i < 50; i++) unvoiced();   // 0.5 s pause between words
        assertThat(smoother.displayHz()).isCloseTo(180, within(1e-9));

        for (int i = 0; i < 60; i++) unvoiced();   // now 1.1 s
        assertThat(smoother.displayHz()).isNaN();
    }

    @Test
    void moves_smoothly_with_time_constant() {
        for (int i = 0; i < 20; i++) voiced(100);
        for (int i = 0; i < 30; i++) voiced(200);  // 0.3 s = one time constant

        // On the semitone scale: 100 -> 200 Hz is 12 semitones; after one time constant
        // about 63% of the way (minus the median filter's 2-frame delay).
        double semis = Notes.semitones(smoother.displayHz()) - Notes.semitones(100);
        assertThat(semis).isBetween(12 * 0.55, 12 * 0.63);
    }

    @Test
    void unvoiced_frames_do_not_pull_value_down() {
        for (int i = 0; i < 10; i++) {
            voiced(220); voiced(220); voiced(220);
            unvoiced(); unvoiced();
        }
        assertThat(smoother.displayHz()).isCloseTo(220, within(1e-9));
    }

    private double voiced(double hz) {
        time += 0.01;
        return smoother.update(new PitchSample(time, new PitchEstimate(hz, 0.95, -20, true)));
    }

    private void unvoiced() {
        time += 0.01;
        smoother.update(new PitchSample(time, PitchEstimate.unvoiced(0.2, -60)));
    }
}
