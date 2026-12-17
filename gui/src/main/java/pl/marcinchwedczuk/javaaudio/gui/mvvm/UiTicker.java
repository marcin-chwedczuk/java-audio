package pl.marcinchwedczuk.javaaudio.gui.mvvm;

/**
 * Calls a callback on the UI thread on every frame (~60 times a second) until stopped.
 * ViewModels use it for time-driven logic (e.g. a hearing test); tests use a manual ticker.
 */
@FunctionalInterface
public interface UiTicker {
    /**
     * @return stops the ticks
     */
    Runnable start(Runnable onTick);
}
