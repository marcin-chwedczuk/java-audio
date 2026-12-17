package pl.marcinchwedczuk.javaaudio.gui.mainwindow;

import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import pl.marcinchwedczuk.javaaudio.domain.Util;

/**
 * ViewModel of the main window.
 * <p>
 * Holds the UI state as observable JavaFX properties and exposes commands
 * (plain methods) that the View invokes. It must not reference any
 * {@code javafx.scene} classes (controls, stages, etc.), so that it can be
 * unit-tested without starting the JavaFX toolkit.
 */
public class MainWindowViewModel {
    private final ReadOnlyStringWrapper message =
            new ReadOnlyStringWrapper(this, "message", Util.quote("Hello, world!"));

    public ReadOnlyStringProperty messageProperty() {
        return message.getReadOnlyProperty();
    }

    public String getMessage() {
        return message.get();
    }

    // --- Commands ---

    public void click() {
        message.set("Clicked!!!");
    }
}
