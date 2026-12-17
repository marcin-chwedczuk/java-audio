package pl.marcinchwedczuk.javaaudio.domain.audio;

import java.util.List;
import java.util.function.Consumer;

/**
 * Access to the audio devices of the computer.
 * An interface so that ViewModels can be tested with a fake implementation.
 */
public interface AudioDevices {
    /** Sample rate used for all streams (mono, 16-bit). */
    float SAMPLE_RATE = 48_000f;

    /**
     * Output devices, starting with {@link AudioDevice#SYSTEM_DEFAULT}.
     * Rescans the devices on every call.
     */
    List<AudioDevice> outputDevices();

    /**
     * Starts playing {@code source} on {@code device} using its own audio thread.
     *
     * @param onError called from the audio thread if playback fails later on;
     *                the stream is already closed by then
     * @throws AudioDeviceException if the device cannot be opened
     */
    AudioStream openOutput(AudioDevice device, AudioSource source, Consumer<Exception> onError)
            throws AudioDeviceException;
}
