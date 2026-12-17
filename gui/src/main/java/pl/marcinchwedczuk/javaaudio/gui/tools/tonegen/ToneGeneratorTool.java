package pl.marcinchwedczuk.javaaudio.gui.tools.tonegen;

import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolContext;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolDescriptor;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolInstance;

/**
 * Registration of the Tone Generator tool.
 */
public final class ToneGeneratorTool {
    private ToneGeneratorTool() { }

    public static final ToolDescriptor DESCRIPTOR = new ToolDescriptor(
            "tone-generator",
            "Tone Generator",
            "Plays a tone with a wave shape you draw or pick from presets.",
            ToneGeneratorTool.class.getResource("ToneGeneratorTool.png"),
            ToneGeneratorTool::create);

    private static ToolInstance create(ToolContext context) {
        var viewModel = new ToneGeneratorViewModel(context.audioDevices(), context.uiDispatcher());
        return new ToolInstance(ToneGeneratorView.load(viewModel), viewModel);
    }
}
