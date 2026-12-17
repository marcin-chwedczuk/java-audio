package pl.marcinchwedczuk.javaaudio.gui.components;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevice;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.ViewModel;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * ViewModel of {@link DeviceSelector}: a list of audio devices and the selected one.
 * Reusable by every tool that needs an input or output device.
 */
public class DeviceSelectorViewModel implements ViewModel {
    private final Supplier<List<AudioDevice>> deviceLister;

    private final ObservableList<AudioDevice> devices = FXCollections.observableArrayList();
    private final ObjectProperty<AudioDevice> selectedDevice =
            new SimpleObjectProperty<>(this, "selectedDevice");

    /**
     * @param deviceLister lists the devices, e.g. {@code audioDevices::outputDevices}
     */
    public DeviceSelectorViewModel(Supplier<List<AudioDevice>> deviceLister) {
        this.deviceLister = Objects.requireNonNull(deviceLister);
        refresh();
    }

    public ObservableList<AudioDevice> devices() {
        return devices;
    }

    public ObjectProperty<AudioDevice> selectedDeviceProperty() {
        return selectedDevice;
    }

    public AudioDevice getSelectedDevice() {
        return selectedDevice.get();
    }

    public void setSelectedDevice(AudioDevice device) {
        selectedDevice.set(device);
    }

    // --- Commands ---

    /** Rescans devices, keeping the current selection if the device is still there. */
    public void refresh() {
        AudioDevice previous = selectedDevice.get();
        devices.setAll(deviceLister.get());

        if (previous != null && devices.contains(previous)) {
            selectedDevice.set(previous);
        } else {
            selectedDevice.set(devices.isEmpty() ? null : devices.getFirst());
        }
    }
}
