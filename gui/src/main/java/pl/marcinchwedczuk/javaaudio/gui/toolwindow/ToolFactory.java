package pl.marcinchwedczuk.javaaudio.gui.toolwindow;

/**
 * Creates a new instance of a tool (a fresh View + ViewModel pair).
 * Called once per opened tool window.
 */
@FunctionalInterface
public interface ToolFactory {
    ToolInstance create(ToolContext context);
}
