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
 * Streams are mono, 16-bit signed little-endian PCM at {@link #SAMPLE_RATE}.
 */
public class JavaSoundAudioDevices implements AudioDevices {
    private static final AudioFormat FORMAT = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);

    /** Samples rendered per write. */
    private static final int CHUNK_FRAMES = 256;

    /** Line buffer, ~43 ms at 48 kHz: low latency for parameter changes, still safe from underruns. */
    private static final int LINE_BUFFER_FRAMES = 2048;

    /** Max time to wait for the source to fade out after close(). */
    private static final long FADE_OUT_TIMEOUT_NANOS = 200_000_000L;

    @Override
    public List<AudioDevice> outputDevices() {
        var devices = new ArrayList<AudioDevice>();
        devices.add(AudioDevice.SYSTEM_DEFAULT);

        var lineInfo = new DataLine.Info(SourceDataLine.class, FORMAT);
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
    public AudioStream openOutput(AudioDevice device, AudioSource source, Consumer<Exception> onError)
            throws AudioDeviceException {
        Objects.requireNonNull(device);
        Objects.requireNonNull(source);
        Objects.requireNonNull(onError);

        SourceDataLine line;
        try {
            line = device.equals(AudioDevice.SYSTEM_DEFAULT)
                    ? AudioSystem.getSourceDataLine(FORMAT)
                    : AudioSystem.getSourceDataLine(FORMAT, findMixer(device));
            line.open(FORMAT, LINE_BUFFER_FRAMES * FORMAT.getFrameSize());
            line.start();
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            throw new AudioDeviceException(
                    "Cannot open \"" + device.name() + "\": " + e.getMessage(), e);
        }

        var stream = new JavaSoundStream(line, source, onError);
        Thread.ofPlatform()
                .name("audio-out-" + device.name())
                .daemon(true)
                .priority(Thread.MAX_PRIORITY)
                .start(stream::run);
        return stream;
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
        private final AudioSource source;
        private final Consumer<Exception> onError;

        private volatile boolean closeRequested = false;

        JavaSoundStream(SourceDataLine line, AudioSource source, Consumer<Exception> onError) {
            this.line = line;
            this.source = source;
            this.onError = onError;
        }

        @Override
        public void close() {
            closeRequested = true;
        }

        void run() {
            float[] samples = new float[CHUNK_FRAMES];
            byte[] bytes = new byte[CHUNK_FRAMES * 2];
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

                    source.render(samples, 0, CHUNK_FRAMES);
                    toPcm16(samples, bytes);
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

        private static void toPcm16(float[] samples, byte[] out) {
            for (int i = 0; i < samples.length; i++) {
                int v = (int) Math.round(Math.clamp(samples[i], -1f, 1f) * 32767.0);
                out[2 * i] = (byte) v;
                out[2 * i + 1] = (byte) (v >> 8);
            }
        }
    }
}
