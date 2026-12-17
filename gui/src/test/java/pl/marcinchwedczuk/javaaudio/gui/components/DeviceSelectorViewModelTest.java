package pl.marcinchwedczuk.javaaudio.gui.components;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevice;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.marcinchwedczuk.javaaudio.gui.components.FakeAudioDevices.SPEAKERS;
import static pl.marcinchwedczuk.javaaudio.gui.components.FakeAudioDevices.USB;

class DeviceSelectorViewModelTest {
    private final FakeAudioDevices devices = new FakeAudioDevices();
    private final DeviceSelectorViewModel viewModel = new DeviceSelectorViewModel(devices::outputDevices);

    @Test
    void lists_devices_and_selects_first() {
        assertThat(viewModel.devices()).containsExactly(AudioDevice.SYSTEM_DEFAULT, SPEAKERS, USB);
        assertThat(viewModel.getSelectedDevice()).isEqualTo(AudioDevice.SYSTEM_DEFAULT);
    }

    @Test
    void refresh_keeps_selection_when_device_still_present() {
        viewModel.setSelectedDevice(USB);
        devices.outputs.remove(SPEAKERS);

        viewModel.refresh();

        assertThat(viewModel.devices()).containsExactly(AudioDevice.SYSTEM_DEFAULT, USB);
        assertThat(viewModel.getSelectedDevice()).isEqualTo(USB);
    }

    @Test
    void refresh_selects_first_device_when_selected_one_is_gone() {
        viewModel.setSelectedDevice(USB);
        devices.outputs.remove(USB);

        viewModel.refresh();

        assertThat(viewModel.getSelectedDevice()).isEqualTo(AudioDevice.SYSTEM_DEFAULT);
    }

    @Test
    void no_selection_without_devices() {
        devices.outputs = new java.util.ArrayList<>(List.of());

        viewModel.refresh();

        assertThat(viewModel.getSelectedDevice()).isNull();
    }
}
