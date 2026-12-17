package pl.marcinchwedczuk.javaaudio.gui.components;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevice;

/**
 * Audio device picker: a combo box and a refresh button.
 * Can be used from FXML ({@code <DeviceSelector fx:id="..."/>});
 * call {@link #bind(DeviceSelectorViewModel)} from the View's initialize().
 */
public class DeviceSelector extends HBox {
    private final ComboBox<AudioDevice> combo = new ComboBox<>();
    private final Button refreshButton = new Button("Refresh");

    private DeviceSelectorViewModel viewModel;

    public DeviceSelector() {
        getStyleClass().add("device-selector");
        setSpacing(6);
        setAlignment(Pos.CENTER_LEFT);

        combo.setMaxWidth(Double.MAX_VALUE);
        combo.setPromptText("No devices");
        HBox.setHgrow(combo, Priority.ALWAYS);

        refreshButton.setTooltip(new Tooltip("Rescan audio devices"));

        getChildren().addAll(combo, refreshButton);
    }

    public void bind(DeviceSelectorViewModel viewModel) {
        if (this.viewModel != null) {
            throw new IllegalStateException("Already bound");
        }
        this.viewModel = viewModel;

        combo.setItems(viewModel.devices());
        combo.valueProperty().bindBidirectional(viewModel.selectedDeviceProperty());
        refreshButton.setOnAction(e -> viewModel.refresh());
    }
}
