package pl.marcinchwedczuk.javaaudio.gui.mvvm;

import javafx.animation.AnimationTimer;

/** {@link UiTicker} driven by a JavaFX {@link AnimationTimer} (once per frame). */
public final class FxUiTicker implements UiTicker {
    @Override
    public Runnable start(Runnable onTick) {
        var timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                onTick.run();
            }
        };
        timer.start();
        return timer::stop;
    }
}
