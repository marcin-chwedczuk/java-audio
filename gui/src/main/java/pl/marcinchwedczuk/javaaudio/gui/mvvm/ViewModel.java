package pl.marcinchwedczuk.javaaudio.gui.mvvm;

/**
 * Base interface for all ViewModels.
 * <p>
 * A ViewModel holds UI state as JavaFX properties ({@code javafx.beans.*})
 * and exposes commands as plain methods. It must not depend on
 * {@code javafx.scene.*} classes.
 * <p>
 * {@link #close()} is called when the owning window is closed. ViewModels
 * that own resources (audio threads, devices, ports) must release them there.
 */
public interface ViewModel extends AutoCloseable {
    @Override
    default void close() { }
}
