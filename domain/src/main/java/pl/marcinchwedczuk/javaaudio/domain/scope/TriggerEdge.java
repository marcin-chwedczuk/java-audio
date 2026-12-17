package pl.marcinchwedczuk.javaaudio.domain.scope;

public enum TriggerEdge {
    RISING("Rising"),
    FALLING("Falling");

    private final String displayName;

    TriggerEdge(String displayName) { this.displayName = displayName; }

    public String displayName() { return displayName; }
}
