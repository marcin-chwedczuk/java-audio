package pl.marcinchwedczuk.javaaudio.gui.launcher;

import javafx.css.PseudoClass;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.VBox;

/**
 * A launcher tile: a 32x32 icon with the tool name underneath.
 * Styled in LauncherView.scss via the {@code .tool-icon} class
 * and the {@code :selected} pseudo-class.
 */
class ToolIconView extends VBox {
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final double ICON_SIZE = 32;

    private final ToolItemViewModel item;

    ToolIconView(ToolItemViewModel item) {
        this.item = item;

        getStyleClass().add("tool-icon");
        setId("tool-" + item.tool().id());

        // Icons are drawn at 2x for HiDPI screens and scaled down.
        ImageView icon = new ImageView(new Image(item.icon().toExternalForm()));
        icon.setFitWidth(ICON_SIZE);
        icon.setFitHeight(ICON_SIZE);
        icon.setPreserveRatio(true);
        icon.setSmooth(true);

        Label name = new Label(item.displayName());
        name.getStyleClass().add("tool-name");
        name.setWrapText(true);

        getChildren().addAll(icon, name);
    }

    ToolItemViewModel item() {
        return item;
    }

    void setSelected(boolean selected) {
        pseudoClassStateChanged(SELECTED, selected);
    }
}
