package pl.marcinchwedczuk.javaaudio.domain.pitch;

/** Musical pitch helpers (equal temperament, A4 = 440 Hz). */
public final class Notes {
    private Notes() { }

    private static final String[] NAMES = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};

    /** Semitones relative to A4 (440 Hz). Pitch is perceived on this logarithmic scale. */
    public static double semitones(double hz) {
        return 12 * Math.log(hz / 440.0) / Math.log(2);
    }

    public static double frequency(double semitones) {
        return 440.0 * Math.pow(2, semitones / 12);
    }

    /** Nearest note in scientific pitch notation, e.g. 196 Hz -> "G3". */
    public static String name(double hz) {
        int midi = (int) Math.round(69 + semitones(hz));
        return NAMES[Math.floorMod(midi, 12)] + (Math.floorDiv(midi, 12) - 1);
    }
}
