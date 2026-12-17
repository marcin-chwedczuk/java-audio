package pl.marcinchwedczuk.javaaudio.gui.toolwindow;

import java.net.URL;
import java.util.Objects;

/**
 * Describes a tool that can be started from the launcher.
 *
 * @param id          unique, stable identifier, e.g. {@code "tone-generator"}
 * @param displayName name shown under the icon and in the window title
 * @param description one-line description shown in the launcher status bar
 * @param icon        icon image (PNG), displayed at 32x32
 * @param factory     creates a new, independent instance of the tool
 */
public record ToolDescriptor(
        String id,
        String displayName,
        String description,
        URL icon,
        ToolFactory factory) {

    public ToolDescriptor {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(icon, "icon (resource not found?)");
        Objects.requireNonNull(factory, "factory");
    }
}
