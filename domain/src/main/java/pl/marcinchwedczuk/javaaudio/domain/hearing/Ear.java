package pl.marcinchwedczuk.javaaudio.domain.hearing;

public enum Ear {
    LEFT("Left", 0),
    RIGHT("Right", 1);

    private final String displayName;
    private final int channel;

    Ear(String displayName, int channel) {
        this.displayName = displayName;
        this.channel = channel;
    }

    public String displayName() {
        return displayName;
    }

    /** Channel index in an interleaved stereo stream. */
    public int channel() {
        return channel;
    }
}
