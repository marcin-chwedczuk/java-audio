package pl.marcinchwedczuk.javaaudio.gui.mvvm;

import javafx.application.Platform;

/** {@link UiDispatcher} running actions on the JavaFX Application Thread. */
public final class FxUiDispatcher implements UiDispatcher {
    @Override
    public void dispatch(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }
}
