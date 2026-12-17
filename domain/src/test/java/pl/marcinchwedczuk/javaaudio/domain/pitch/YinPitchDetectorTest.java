package pl.marcinchwedczuk.javaaudio.domain.pitch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class YinPitchDetectorTest {
    private static final double RATE = 16_000;
    private final YinPitchDetector detector = new YinPitchDetector(RATE, 60, 500, 400);

    @ParameterizedTest
    @ValueSource(doubles = {65, 98.5, 120, 155, 196, 247, 330, 440})
    void finds_pitch_of_voice_like_signal(double hz) {
        double[] x = SyntheticVoice.toDouble(SyntheticVoice.steady(hz, 0.2, RATE));
        var estimate = detector.detect(x, 100);

        assertThat(estimate.voiced()).isTrue();
        assertThat(estimate.frequencyHz()).isCloseTo(hz, within(hz * 0.003));
        assertThat(estimate.clarity()).isGreaterThan(0.9);
    }

    @Test
    void finds_missing_fundamental() {
        // Harmonics 2, 3, 4... of 120 Hz only: we still hear 120 Hz (like on a phone).
        double[] x = SyntheticVoice.toDouble(SyntheticVoice.generate(t -> 120, 0.2, RATE, 0.3, 1, 0, 1));
        assertThat(detector.detect(x, 0).frequencyHz()).isCloseTo(120, within(0.5));
    }

    @Test
    void pure_sine_is_detected() {
        double[] x = new double[detector.requiredSamples()];
        for (int i = 0; i < x.length; i++) x[i] = 0.5 * Math.sin(2 * Math.PI * 210 * i / RATE);
        assertThat(detector.detect(x, 0).frequencyHz()).isCloseTo(210, within(0.3));
    }

    @Test
    void noise_is_unvoiced() {
        var random = new Random(5);
        double[] x = new double[detector.requiredSamples()];
        for (int i = 0; i < x.length; i++) x[i] = 0.3 * random.nextGaussian();
        assertThat(detector.detect(x, 0).voiced()).isFalse();
    }

    @Test
    void quiet_signal_is_unvoiced_and_silence_too() {
        double[] quiet = SyntheticVoice.toDouble(SyntheticVoice.generate(t -> 150, 0.2, RATE, 0.0003, 0, 0, 1));
        var estimate = detector.detect(quiet, 0);
        assertThat(estimate.frequencyHz()).isCloseTo(150, within(1.0));  // still periodic...
        assertThat(estimate.voiced()).isFalse();                         // ...but below the level gate

        var silence = detector.detect(new double[detector.requiredSamples()], 0);
        assertThat(silence.voiced()).isFalse();
        assertThat(silence.levelDb()).isLessThan(-200);
    }

    @Test
    void tolerates_some_noise() {
        double[] x = SyntheticVoice.toDouble(SyntheticVoice.generate(t -> 180, 0.2, RATE, 0.3, 0, 0.01, 3));
        var estimate = detector.detect(x, 0);
        assertThat(estimate.voiced()).isTrue();
        assertThat(estimate.frequencyHz()).isCloseTo(180, within(1.0));
    }
}
