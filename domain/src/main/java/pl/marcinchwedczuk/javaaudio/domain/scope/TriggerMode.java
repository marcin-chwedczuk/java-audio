package pl.marcinchwedczuk.javaaudio.domain.scope;

public enum TriggerMode {
    /** Shows triggered frames, and free-runs (untriggered) when there is no trigger for a while. */
    AUTO("Auto"),
    /** Shows only triggered frames; keeps the last one while waiting. */
    NORMAL("Normal");

    private final String displayName;

    TriggerMode(String displayName) { this.displayName = displayName; }

    public String displayName() { return displayName; }
}
