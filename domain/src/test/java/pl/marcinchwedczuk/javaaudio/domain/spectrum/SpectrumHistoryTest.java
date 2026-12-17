package pl.marcinchwedczuk.javaaudio.domain.spectrum;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SpectrumHistoryTest {
    @Test
    void keeps_newest_frames_within_limits() {
        var history = new SpectrumHistory(3, 1_000_000);
        for (int i = 0; i < 5; i++) history.add(frame(64, i));

        assertThat(history.size()).isEqualTo(3);
        assertThat(history.fromNewest(0).levelsDb()[0]).isEqualTo(4);
        assertThat(history.fromNewest(2).levelsDb()[0]).isEqualTo(2);
    }

    @Test
    void limits_memory_used_by_large_frames() {
        var history = new SpectrumHistory(100, 33 * 10);
        for (int i = 0; i < 20; i++) history.add(frame(64, i));  // 33 levels each
        assertThat(history.size()).isEqualTo(10);
    }

    private static SpectrumFrame frame(int fft, double marker) {
        double[] levels = new double[fft / 2 + 1];
        levels[0] = marker;
        return new SpectrumFrame(48_000, fft, levels);
    }
}
