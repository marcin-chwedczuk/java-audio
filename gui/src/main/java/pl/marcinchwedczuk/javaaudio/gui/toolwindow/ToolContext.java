package pl.marcinchwedczuk.javaaudio.gui.toolwindow;

import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevices;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiDispatcher;

import java.util.Objects;

/**
 * Application services available to tools. Created once in {@code App}.
 */
public record ToolContext(AudioDevices audioDevices, UiDispatcher uiDispatcher) {
    public ToolContext {
        Objects.requireNonNull(audioDevices);
        Objects.requireNonNull(uiDispatcher);
    }
}
