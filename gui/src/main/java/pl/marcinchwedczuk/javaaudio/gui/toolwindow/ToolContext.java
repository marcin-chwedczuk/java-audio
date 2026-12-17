package pl.marcinchwedczuk.javaaudio.gui.toolwindow;

import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevices;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiDispatcher;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiTicker;

import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Application services available to tools. Created once in {@code App}.
 *
 * @param nanoClock monotonic time in nanoseconds, e.g. {@code System::nanoTime}
 */
public record ToolContext(
        AudioDevices audioDevices,
        UiDispatcher uiDispatcher,
        UiTicker uiTicker,
        LongSupplier nanoClock) {

    public ToolContext {
        Objects.requireNonNull(audioDevices);
        Objects.requireNonNull(uiDispatcher);
        Objects.requireNonNull(uiTicker);
        Objects.requireNonNull(nanoClock);
    }
}
