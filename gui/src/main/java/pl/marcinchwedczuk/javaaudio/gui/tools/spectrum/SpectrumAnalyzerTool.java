package pl.marcinchwedczuk.javaaudio.gui.tools.spectrum;

import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolContext;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolDescriptor;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolInstance;

/**
 * Registration of the Spectrum Analyzer tool.
 */
public final class SpectrumAnalyzerTool {
    private SpectrumAnalyzerTool() { }

    public static final ToolDescriptor DESCRIPTOR = new ToolDescriptor(
            "spectrum-analyzer",
            "Spectrum Analyzer",
            "Shows a live spectrogram of an input: frequency over time, with loudness as color.",
            SpectrumAnalyzerTool.class.getResource("SpectrumAnalyzerTool.png"),
            SpectrumAnalyzerTool::create);

    private static ToolInstance create(ToolContext context) {
        var viewModel = new SpectrumAnalyzerViewModel(
                context.audioDevices(), context.uiDispatcher(), context.uiTicker());
        return new ToolInstance(SpectrumAnalyzerView.load(viewModel), viewModel);
    }
}
