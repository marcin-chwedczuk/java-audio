package pl.marcinchwedczuk.javaaudio.domain.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.SourceDataLine;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * {@link AudioDevices} implemented with Java Sound ({@code javax.sound.sampled}).
 * Streams are signed little-endian PCM, 16 or 24 bit, mono or stereo.
 */
public class JavaSoundAudioDevices implements AudioDevices {
    /** Frames rendered per write. */
    private static final int CHUNK_FRAMES = 256;

    /** Line buffer length: low latency for parameter changes, still safe from underruns. */
    private static final double LINE_BUFFER_SECONDS = 0.043;

    /** Max time to wait for the source to fade out after close(). */
    private static final long FADE_OUT_TIMEOUT_NANOS = 200_000_000L;

    @Override
    public List<AudioDevice> outputDevices() {
        var devices = new ArrayList<AudioDevice>();
        devices.add(AudioDevice.SYSTEM_DEFAULT);

        var lineInfo = new DataLine.Info(SourceDataLine.class, toJavaFormat(StreamFormat.MONO_48K_16));
        for (Mixer.Info info : AudioSystem.getMixerInfo()) {
            try {
                if (AudioSystem.getMixer(info).isLineSupported(lineInfo)) {
                    devices.add(new AudioDevice(idOf(info), info.getName()));
                }
            } catch (RuntimeException e) {
                // Some drivers throw for exotic devices; skip them.
            }
        }
        return devices;
    }

    @Override
    public AudioStream openOutput(AudioDevice device, List<StreamFormat> formats,
                                  AudioSource source, Consumer<Exception> onError)
            throws AudioDeviceException {
        Objects.requireNonNull(device);
        Objects.requireNonNull(source);
        Objects.requireNonNull(onError);
        if (formats.isEmpty()) throw new IllegalArgumentException("no formats");

        Exception lastError = null;
        for (StreamFormat format : formats) {
            AudioFormat javaFormat = toJavaFormat(format);
            try {
                SourceDataLine line = device.equals(AudioDevice.SYSTEM_DEFAULT)
                        ? AudioSystem.getSourceDataLine(javaFormat)
                        : AudioSystem.getSourceDataLine(javaFormat, findMixer(device));
                int bufferFrames = (int) (format.sampleRate() * LINE_BUFFER_SECONDS);
                line.open(javaFormat, bufferFrames * javaFormat.getFrameSize());
                line.start();

                source.prepare(format);
                var stream = new JavaSoundStream(line, format, source, onError);
                Thread.ofPlatform()
                        .name("audio-out-" + device.name())
                        .daemon(true)
                        .priority(Thread.MAX_PRIORITY)
                        .start(stream::run);
                return stream;
            } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
                lastError = e;  // try the next format
            }
        }

        throw new AudioDeviceException(
                "Cannot open \"" + device.name() + "\": " + lastError.getMessage(), lastError);
    }

    private static AudioFormat toJavaFormat(StreamFormat f) {
        return new AudioFormat(f.sampleRate(), f.bitsPerSample(), f.channels(), true, false);
    }

    private static Mixer.Info findMixer(AudioDevice device) {
        for (Mixer.Info info : AudioSystem.getMixerInfo()) {
            if (idOf(info).equals(device.id())) {
                return info;
            }
        }
        throw new IllegalArgumentException("device not found (unplugged?)");
    }

    private static String idOf(Mixer.Info info) {
        return info.getVendor() + "/" + info.getName();
    }

    private static final class JavaSoundStream implements AudioStream {
        private final SourceDataLine line;
        private final StreamFormat format;
        private final AudioSource source;
        private final Consumer<Exception> onError;
        private final PcmEncoder encoder;

        private volatile boolean closeRequested = false;

        JavaSoundStream(SourceDataLine line, StreamFormat format, AudioSource source, Consumer<Exception> onError) {
            this.line = line;
            this.format = format;
            this.source = source;
            this.onError = onError;
            this.encoder = new PcmEncoder(format.bitsPerSample());
        }

        @Override
        public StreamFormat format() {
            return format;
        }

        @Override
        public void close() {
            closeRequested = true;
        }

        void run() {
            int samplesPerChunk = CHUNK_FRAMES * format.channels();
            float[] samples = new float[samplesPerChunk];
            byte[] bytes = new byte[samplesPerChunk * format.bitsPerSample() / 8];
            long closeDeadline = Long.MAX_VALUE;

            try {
                while (true) {
                    if (closeRequested) {
                        if (closeDeadline == Long.MAX_VALUE) {
                            closeDeadline = System.nanoTime() + FADE_OUT_TIMEOUT_NANOS;
                        }
                        if (source.isSilent() || System.nanoTime() > closeDeadline) {
                            break;
                        }
                    }

                    source.render(samples, 0, samplesPerChunk);
                    encoder.encode(samples, samplesPerChunk, bytes);
                    line.write(bytes, 0, bytes.length);  // blocks while the buffer is full
                }
                line.drain();
            } catch (Exception e) {
                onError.accept(e);
            } finally {
                line.stop();
                line.close();
            }
        }
    }
}
