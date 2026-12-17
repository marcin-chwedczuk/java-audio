package pl.marcinchwedczuk.javaaudio.gui.tools.example;

import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.ViewModel;

/**
 * ViewModel of the example tool: counts clicks on the OK button.
 */
public class ExampleToolViewModel implements ViewModel {
    private final ReadOnlyStringWrapper message =
            new ReadOnlyStringWrapper(this, "message", "Press OK");

    private int okCount = 0;

    public ReadOnlyStringProperty messageProperty() {
        return message.getReadOnlyProperty();
    }

    public String getMessage() {
        return message.get();
    }

    // --- Commands ---

    public void ok() {
        okCount++;
        message.set("OK pressed " + okCount + " time(s)");
    }

    @Override
    public void close() {
        // Nothing to release. Real tools stop audio threads, release devices etc.
    }
}
