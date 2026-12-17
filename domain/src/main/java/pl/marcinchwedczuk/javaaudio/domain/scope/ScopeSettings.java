package pl.marcinchwedczuk.javaaudio.domain.scope;

/**
 * @param windowSeconds  time shown on the screen; the trigger point is in the middle
 * @param level          trigger level in full-scale units
 * @param triggerChannel 0-based
 * @param hysteresis     the signal must first go this far to the other side of the level,
 *                       so noise around the level does not trigger
 * @param earliest       use the first new trigger instead of the newest one (single capture:
 *                       show the start of an event, not a later cycle of it)
 */
public record ScopeSettings(double windowSeconds, TriggerMode mode, TriggerEdge edge,
                            double level, int triggerChannel, double hysteresis, boolean earliest) {
    public ScopeSettings(double windowSeconds, TriggerMode mode, TriggerEdge edge,
                         double level, int triggerChannel, double hysteresis) {
        this(windowSeconds, mode, edge, level, triggerChannel, hysteresis, false);
    }
}
