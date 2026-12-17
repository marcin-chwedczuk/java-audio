package pl.marcinchwedczuk.javaaudio.domain.audio;

import java.util.List;
import java.util.function.Consumer;

/**
 * Access to the audio devices of the computer.
 * An interface so that ViewModels can be tested with a fake implementation.
 */
public interface AudioDevices {
    /** Sample rate of the default (mono, 16-bit) stream format. */
    float SAMPLE_RATE = StreamFormat.MONO_48K_16.sampleRate();

    /**
     * Output devices, starting with {@link AudioDevice#SYSTEM_DEFAULT}.
     * Rescans the devices on every call.
     */
    List<AudioDevice> outputDevices();

    /**
     * Starts playing {@code source} on {@code device} using its own audio thread.
     *
     * @param formats acceptable formats, best first; the first one the device
     *                supports is used (see {@link AudioStream#format()})
     * @param onError called from the audio thread if playback fails later on;
     *                the stream is already closed by then
     * @throws AudioDeviceException if the device cannot be opened with any of the formats
     */
    AudioStream openOutput(AudioDevice device, List<StreamFormat> formats,
                           AudioSource source, Consumer<Exception> onError)
            throws AudioDeviceException;

    /**
     * Input devices (microphones, line inputs), starting with {@link AudioDevice#SYSTEM_DEFAULT}.
     * Rescans the devices on every call.
     */
    List<AudioDevice> inputDevices();

    /**
     * Starts recording from {@code device} into {@code sink} on its own audio thread.
     * {@link AudioStream#close()} stops recording.
     * <p>
     * Note: on macOS the first recording triggers the microphone permission prompt;
     * if permission is denied, the stream delivers silence.
     *
     * @param formats acceptable formats, best first
     * @param onError called from the audio thread if recording fails later on
     * @throws AudioDeviceException if the device cannot be opened with any of the formats
     */
    AudioStream openInput(AudioDevice device, List<StreamFormat> formats,
                          AudioSink sink, Consumer<Exception> onError)
            throws AudioDeviceException;

    /** Opens a mono, 16-bit, 48 kHz stream. */
    default AudioStream openOutput(AudioDevice device, AudioSource source, Consumer<Exception> onError)
            throws AudioDeviceException {
        return openOutput(device, List.of(StreamFormat.MONO_48K_16), source, onError);
    }
}
