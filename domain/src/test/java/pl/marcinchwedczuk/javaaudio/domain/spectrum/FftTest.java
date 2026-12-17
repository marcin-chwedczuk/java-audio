package pl.marcinchwedczuk.javaaudio.domain.spectrum;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class FftTest {
    @ParameterizedTest
    @ValueSource(ints = {2, 4, 8, 64, 1024})
    void matches_direct_dft_on_random_input(int n) {
        var random = new Random(n);
        double[] re = new double[n], im = new double[n];
        for (int i = 0; i < n; i++) { re[i] = random.nextGaussian(); im[i] = random.nextGaussian(); }

        double[] expRe = new double[n], expIm = new double[n];
        for (int k = 0; k < n; k++) {
            for (int t = 0; t < n; t++) {
                double a = -2 * Math.PI * k * t / n;
                expRe[k] += re[t] * Math.cos(a) - im[t] * Math.sin(a);
                expIm[k] += re[t] * Math.sin(a) + im[t] * Math.cos(a);
            }
        }

        new Fft(n).transform(re, im);

        for (int k = 0; k < n; k++) {
            assertThat(re[k]).as("re[%d]", k).isCloseTo(expRe[k], within(1e-9 * n));
            assertThat(im[k]).as("im[%d]", k).isCloseTo(expIm[k], within(1e-9 * n));
        }
    }

    @Test
    void cosine_lands_in_its_bin() {
        int n = 256;
        double[] re = new double[n], im = new double[n];
        for (int i = 0; i < n; i++) re[i] = Math.cos(2 * Math.PI * 10 * i / n);

        new Fft(n).transform(re, im);

        assertThat(re[10]).isCloseTo(n / 2.0, within(1e-9));
        assertThat(re[n - 10]).isCloseTo(n / 2.0, within(1e-9));
        assertThat(Math.hypot(re[11], im[11])).isLessThan(1e-9);
    }

    @Test
    void rejects_non_power_of_two() {
        assertThatThrownBy(() -> new Fft(100)).isInstanceOf(IllegalArgumentException.class);
    }
}
