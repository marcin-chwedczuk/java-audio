package pl.marcinchwedczuk.javaaudio.gui.tools.pitch;

import javafx.scene.paint.Color;
import pl.marcinchwedczuk.javaaudio.domain.pitch.VoiceRange;

/** Colors of the voice ranges, shared by the gauge, the trace and the statistics (see the .scss too). */
final class RangeColors {
    private RangeColors() { }

    static Color of(VoiceRange range) {
        return switch (range) {
            case MALE -> Color.web("#4a8fd6");
            case ANDROGYNOUS -> Color.web("#9a6fcf");
            case FEMALE -> Color.web("#de6f8e");
        };
    }

    /** Light tint for backgrounds. */
    static Color tint(VoiceRange range) {
        return of(range).interpolate(Color.WHITE, 0.82);
    }
}
