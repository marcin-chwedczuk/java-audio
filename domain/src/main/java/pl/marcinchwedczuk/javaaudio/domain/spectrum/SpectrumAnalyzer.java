package pl.marcinchwedczuk.javaaudio.domain.spectrum;

import pl.marcinchwedczuk.javaaudio.domain.audio.AudioSink;
import pl.marcinchwedczuk.javaaudio.domain.audio.StreamFormat;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Turns recorded audio into a stream of {@link SpectrumFrame}s for a spectrogram.
 * <p>
 * Keeps the last {@code fftSize} samples (channels are mixed to mono) and every
 * {@code sampleRate / columnsPerSecond} samples computes a Hann-windowed FFT of them.
 * Blocks overlap when the hop is shorter than the FFT size, which keeps the
 * spectrogram smooth in time even with large FFTs.
 *
 * <h2>Threading</h2>
 * {@link #consume} runs on the audio thread; {@link #drain()} and
 * {@link #setSettings} may be called from any thread (normally the UI thread).
 */
public final class SpectrumAnalyzer implements AudioSink {
    /**
     * @param fftSize          power of two; larger = finer frequency resolution, coarser time resolution
     * @param columnsPerSecond spectrum frames per second (spectrogram scroll speed)
     */
    public record Settings(int fftSize, double columnsPerSecond) {
        public Settings {
            if (fftSize < 64 || Integer.bitCount(fftSize) != 1) throw new IllegalArgumentException("fftSize: " + fftSize);
            if (!(columnsPerSecond > 0)) throw new IllegalArgumentException("columnsPerSecond: " + columnsPerSecond);
        }
    }

    /** Frames not drained (e.g. while the UI is busy) beyond this are dropped, oldest first. */
    public static final int MAX_QUEUED_FRAMES = 1000;

    private final AtomicReference<Settings> pendingSettings = new AtomicReference<>();
    private final ConcurrentLinkedQueue<SpectrumFrame> frames = new ConcurrentLinkedQueue<>();
    private final AtomicInteger queued = new AtomicInteger();

    // Audio thread state.
    private double sampleRate = 48_000;
    private int channels = 1;
    private Settings settings;
    private Fft fft;
    private double[] window;
    private double windowSum;
    private double[] history;      // circular buffer of the last fftSize samples
    private int historyPos;
    private long samplesSeen;
    private double untilNextFrame;
    private double[] re, im;

    public SpectrumAnalyzer(Settings settings) {
        apply(Objects.requireNonNull(settings));
    }

    @Override
    public void prepare(StreamFormat format) {
        this.sampleRate = format.sampleRate();
        this.channels = format.channels();
        apply(settings);
    }

    /** New settings take effect at the next audio buffer. */
    public void setSettings(Settings settings) {
        pendingSettings.set(Objects.requireNonNull(settings));
    }

    /** All frames computed since the last call, oldest first. */
    public List<SpectrumFrame> drain() {
        var result = new ArrayList<SpectrumFrame>();
        SpectrumFrame f;
        while ((f = frames.poll()) != null) {
            queued.decrementAndGet();
            result.add(f);
        }
        return result;
    }

    @Override
    public void consume(float[] buffer, int offset, int length) {
        Settings pending = pendingSettings.getAndSet(null);
        if (pending != null) apply(pending);

        double hop = sampleRate / settings.columnsPerSecond();
        for (int i = offset; i < offset + length; i += channels) {
            double mono = 0;
            for (int c = 0; c < channels; c++) mono += buffer[i + c];
            mono /= channels;

            history[historyPos] = mono;
            historyPos = (historyPos + 1) % history.length;
            samplesSeen++;

            untilNextFrame -= 1;
            if (untilNextFrame <= 0) {
                untilNextFrame += hop;
                if (samplesSeen >= history.length) {
                    publish(computeFrame());
                }
            }
        }
    }

    private void apply(Settings s) {
        boolean sizeChanged = settings == null || settings.fftSize() != s.fftSize() || history == null;
        settings = s;
        if (sizeChanged) {
            int n = s.fftSize();
            fft = new Fft(n);
            window = new double[n];
            windowSum = 0;
            for (int i = 0; i < n; i++) {
                window[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / n);  // Hann
                windowSum += window[i];
            }
            history = new double[n];
            historyPos = 0;
            samplesSeen = 0;
            re = new double[n];
            im = new double[n];
        }
        untilNextFrame = Math.min(untilNextFrame, sampleRate / s.columnsPerSecond());
        if (untilNextFrame <= 0) untilNextFrame = sampleRate / s.columnsPerSecond();
    }

    private SpectrumFrame computeFrame() {
        int n = history.length;
        for (int i = 0; i < n; i++) {
            re[i] = history[(historyPos + i) % n] * window[i];
            im[i] = 0;
        }
        fft.transform(re, im);

        double[] levels = new double[n / 2 + 1];
        // Scale so that a full-scale sine (amplitude 1) reads 0 dBFS:
        // its energy is split between bins k and n-k, each with |X| = A * windowSum / 2.
        double scale = 2.0 / windowSum;
        for (int k = 0; k <= n / 2; k++) {
            double mag = Math.hypot(re[k], im[k]) * scale;
            if (k == 0 || k == n / 2) mag /= 2;
            levels[k] = 20 * Math.log10(Math.max(mag, 1e-12));
        }
        return new SpectrumFrame(sampleRate, n, levels);
    }

    private void publish(SpectrumFrame frame) {
        frames.add(frame);
        if (queued.incrementAndGet() > MAX_QUEUED_FRAMES) {
            if (frames.poll() != null) queued.decrementAndGet();
        }
    }
}
