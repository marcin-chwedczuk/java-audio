package pl.marcinchwedczuk.javaaudio.domain.pitch;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PitchStatisticsAndRangesTest {
    @Test
    void ranges_have_fixed_boundaries() {
        assertThat(VoiceRange.of(100)).isEqualTo(VoiceRange.MALE);
        assertThat(VoiceRange.of(144.9)).isEqualTo(VoiceRange.MALE);
        assertThat(VoiceRange.of(145)).isEqualTo(VoiceRange.ANDROGYNOUS);
        assertThat(VoiceRange.of(174.9)).isEqualTo(VoiceRange.ANDROGYNOUS);
        assertThat(VoiceRange.of(175)).isEqualTo(VoiceRange.FEMALE);
    }

    @Test
    void note_names() {
        assertThat(Notes.name(440)).isEqualTo("A4");
        assertThat(Notes.name(196)).isEqualTo("G3");
        assertThat(Notes.name(261.63)).isEqualTo("C4");
        assertThat(Notes.name(116.54)).isEqualTo("A#2");
        assertThat(Notes.frequency(Notes.semitones(123.4))).isCloseTo(123.4, within(1e-9));
    }

    @Test
    void statistics() {
        var stats = new PitchStatistics(0.01);
        for (int i = 0; i < 50; i++) stats.add(120);   // male
        for (int i = 0; i < 30; i++) stats.add(160);   // androgynous
        for (int i = 0; i < 20; i++) stats.add(200);   // female
        stats.add(Double.NaN);                         // ignored

        assertThat(stats.voicedSeconds()).isCloseTo(1.0, within(1e-9));
        assertThat(stats.medianHz()).isCloseTo(Notes.frequency((Notes.semitones(120) + Notes.semitones(160)) / 2), within(0.01));
        assertThat(stats.percentileHz(10)).isCloseTo(120, within(1e-9));
        assertThat(stats.percentileHz(90)).isCloseTo(200, within(1e-9));
        assertThat(stats.rangeShares().get(VoiceRange.MALE)).isCloseTo(0.5, within(1e-9));
        assertThat(stats.rangeShares().get(VoiceRange.ANDROGYNOUS)).isCloseTo(0.3, within(1e-9));
        assertThat(stats.rangeShares().get(VoiceRange.FEMALE)).isCloseTo(0.2, within(1e-9));

        stats.reset();
        assertThat(stats.isEmpty()).isTrue();
        assertThat(stats.medianHz()).isNaN();
    }
}
