package pl.marcinchwedczuk.javaaudio.gui.components;

import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevice;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDeviceException;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevices;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioSource;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioStream;
import pl.marcinchwedczuk.javaaudio.domain.audio.StreamFormat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** In-memory {@link AudioDevices} for ViewModel tests. */
public class FakeAudioDevices implements AudioDevices {
    public static final AudioDevice SPEAKERS = new AudioDevice("speakers", "Speakers");
    public static final AudioDevice USB = new AudioDevice("usb", "USB Audio");

    public List<AudioDevice> outputs = new ArrayList<>(List.of(AudioDevice.SYSTEM_DEFAULT, SPEAKERS, USB));
    public final List<FakeStream> streams = new ArrayList<>();
    public AudioDevice busyDevice = null;
    /** Formats the fake devices accept; null = all. */
    public List<StreamFormat> supportedFormats = null;

    @Override
    public List<AudioDevice> outputDevices() {
        return List.copyOf(outputs);
    }

    @Override
    public AudioStream openOutput(AudioDevice device, List<StreamFormat> formats,
                                  AudioSource source, Consumer<Exception> onError)
            throws AudioDeviceException {
        if (device.equals(busyDevice)) {
            throw new AudioDeviceException("Device " + device.name() + " is busy.", null);
        }
        StreamFormat format = formats.stream()
                .filter(f -> supportedFormats == null || supportedFormats.contains(f))
                .findFirst()
                .orElseThrow(() -> new AudioDeviceException("Format not supported.", null));
        source.prepare(format);
        var stream = new FakeStream(device, format, source, onError);
        streams.add(stream);
        return stream;
    }

    public FakeStream lastStream() {
        return streams.getLast();
    }

    public static final class FakeStream implements AudioStream {
        public final AudioDevice device;
        public final StreamFormat format;
        public final AudioSource source;
        private final Consumer<Exception> onError;
        public boolean closed = false;

        FakeStream(AudioDevice device, StreamFormat format, AudioSource source, Consumer<Exception> onError) {
            this.device = device;
            this.format = format;
            this.source = source;
            this.onError = onError;
        }

        /** Renders {@code frames} frames (interleaved samples) like the audio thread would. */
        public float[] render(int frames) {
            float[] buffer = new float[frames * format.channels()];
            for (int off = 0; off < buffer.length; off += 512) {
                source.render(buffer, off, Math.min(512, buffer.length - off));
            }
            return buffer;
        }

        @Override
        public StreamFormat format() {
            return format;
        }

        /** Simulates a failure on the audio thread. */
        public void fail(Exception e) {
            closed = true;
            onError.accept(e);
        }

        @Override
        public void close() {
            closed = true;
        }
    }
}
