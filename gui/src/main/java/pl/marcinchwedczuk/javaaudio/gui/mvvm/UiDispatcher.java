package pl.marcinchwedczuk.javaaudio.gui.mvvm;

/**
 * Runs code on the UI thread. ViewModels use it to apply results coming from
 * background threads (e.g. audio errors) to their properties.
 * In unit tests use {@link #IMMEDIATE}.
 */
@FunctionalInterface
public interface UiDispatcher {
    void dispatch(Runnable action);

    /** Runs the action on the calling thread; for unit tests. */
    UiDispatcher IMMEDIATE = Runnable::run;
}
