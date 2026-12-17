package pl.marcinchwedczuk.javaaudio.gui.tools.scope;

import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolContext;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolDescriptor;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolInstance;

/**
 * Registration of the Oscilloscope tool.
 */
public final class OscilloscopeTool {
    private OscilloscopeTool() { }

    public static final ToolDescriptor DESCRIPTOR = new ToolDescriptor(
            "oscilloscope",
            "Oscilloscope",
            "Shows the waveform of an input with a stable trigger, and measures frequency, amplitude and duty cycle.",
            OscilloscopeTool.class.getResource("OscilloscopeTool.png"),
            OscilloscopeTool::create);

    private static ToolInstance create(ToolContext context) {
        var viewModel = new OscilloscopeViewModel(context.audioDevices(), context.uiDispatcher(), context.uiTicker());
        return new ToolInstance(OscilloscopeView.load(viewModel), viewModel);
    }
}
