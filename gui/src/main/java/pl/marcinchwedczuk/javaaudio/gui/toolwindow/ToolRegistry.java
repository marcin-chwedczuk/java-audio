package pl.marcinchwedczuk.javaaudio.gui.toolwindow;

import java.util.HashSet;
import java.util.List;

/**
 * All tools available in the application, in the order shown in the launcher.
 */
public record ToolRegistry(List<ToolDescriptor> tools) {
    public ToolRegistry {
        tools = List.copyOf(tools);

        var ids = new HashSet<String>();
        for (ToolDescriptor tool : tools) {
            if (!ids.add(tool.id())) {
                throw new IllegalArgumentException("Duplicate tool id: " + tool.id());
            }
        }
    }
}
