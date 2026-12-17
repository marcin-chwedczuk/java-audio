package pl.marcinchwedczuk.javaaudio.gui.launcher;

import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolDescriptor;

import java.net.URL;

/**
 * A single icon in the launcher.
 */
public class ToolItemViewModel {
    private final ToolDescriptor tool;

    public ToolItemViewModel(ToolDescriptor tool) {
        this.tool = tool;
    }

    public ToolDescriptor tool() {
        return tool;
    }

    public String displayName() {
        return tool.displayName();
    }

    public String description() {
        return tool.description();
    }

    public URL icon() {
        return tool.icon();
    }
}
