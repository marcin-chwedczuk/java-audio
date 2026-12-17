package pl.marcinchwedczuk.javaaudio.gui.tools.example;

import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolContext;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolDescriptor;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolInstance;

/**
 * Registration of the example tool. Copy this package to create a new tool,
 * then add its DESCRIPTOR to the registry in App.
 */
public final class ExampleTool {
    private ExampleTool() { }

    public static final ToolDescriptor DESCRIPTOR = new ToolDescriptor(
            "example",
            "Example Tool",
            "An example tool with a single OK button.",
            ExampleTool.class.getResource("ExampleTool.png"),
            ExampleTool::create);

    private static ToolInstance create(ToolContext context) {
        var viewModel = new ExampleToolViewModel();
        return new ToolInstance(ExampleToolView.load(viewModel), viewModel);
    }
}
