package pl.marcinchwedczuk.javaaudio.gui.toolwindow;

import javafx.scene.Parent;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.ViewModel;

import java.util.Objects;

/**
 * A single running instance of a tool: the root of its View and its ViewModel.
 * The ViewModel is closed when the tool window is closed.
 */
public record ToolInstance(Parent root, ViewModel viewModel) {
    public ToolInstance {
        Objects.requireNonNull(root, "root");
        Objects.requireNonNull(viewModel, "viewModel");
    }
}
