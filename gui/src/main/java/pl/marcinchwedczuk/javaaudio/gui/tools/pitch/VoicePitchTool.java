package pl.marcinchwedczuk.javaaudio.gui.tools.pitch;

import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolContext;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolDescriptor;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolInstance;

/**
 * Registration of the Voice Pitch tool.
 */
public final class VoicePitchTool {
    private VoicePitchTool() { }

    public static final ToolDescriptor DESCRIPTOR = new ToolDescriptor(
            "voice-pitch",
            "Voice Pitch",
            "Shows the pitch of your voice on a meter with male, androgynous and female ranges.",
            VoicePitchTool.class.getResource("VoicePitchTool.png"),
            VoicePitchTool::create);

    private static ToolInstance create(ToolContext context) {
        var viewModel = new VoicePitchViewModel(context.audioDevices(), context.uiDispatcher(), context.uiTicker());
        return new ToolInstance(VoicePitchView.load(viewModel), viewModel);
    }
}
