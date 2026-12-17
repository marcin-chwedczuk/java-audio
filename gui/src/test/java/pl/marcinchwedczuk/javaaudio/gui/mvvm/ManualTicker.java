package pl.marcinchwedczuk.javaaudio.gui.mvvm;

/** {@link UiTicker} for tests: ticks only when {@link #tick()} is called. */
public class ManualTicker implements UiTicker {
    private Runnable onTick;

    @Override
    public Runnable start(Runnable onTick) {
        if (this.onTick != null) throw new IllegalStateException("Already running");
        this.onTick = onTick;
        return () -> this.onTick = null;
    }

    public boolean isRunning() {
        return onTick != null;
    }

    public void tick() {
        if (onTick != null) onTick.run();
    }
}
