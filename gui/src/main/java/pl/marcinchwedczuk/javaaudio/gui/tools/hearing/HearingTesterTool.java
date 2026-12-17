package pl.marcinchwedczuk.javaaudio.gui.tools.hearing;

import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolContext;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolDescriptor;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolInstance;

import java.util.Random;

/**
 * Registration of the Hearing Tester tool.
 */
public final class HearingTesterTool {
    private HearingTesterTool() { }

    public static final ToolDescriptor DESCRIPTOR = new ToolDescriptor(
            "hearing-tester",
            "Hearing Tester",
            "Measures how quiet a tone you can hear per frequency and ear, and your highest audible frequency.",
            HearingTesterTool.class.getResource("HearingTesterTool.png"),
            HearingTesterTool::create);

    private static ToolInstance create(ToolContext context) {
        var viewModel = new HearingTesterViewModel(context.audioDevices(), context.uiDispatcher(),
                context.uiTicker(), context.nanoClock(), new Random());
        return new ToolInstance(HearingTesterView.load(viewModel), viewModel);
    }
}
