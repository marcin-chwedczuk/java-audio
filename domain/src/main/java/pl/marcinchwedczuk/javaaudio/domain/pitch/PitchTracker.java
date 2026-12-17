package pl.marcinchwedczuk.javaaudio.domain.pitch;

import pl.marcinchwedczuk.javaaudio.domain.audio.AudioSink;
import pl.marcinchwedczuk.javaaudio.domain.audio.StreamFormat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runs {@link YinPitchDetector} on recorded audio every {@link #HOP_SECONDS}.
 * <p>
 * Input is mixed to mono and decimated to about {@link #ANALYSIS_RATE} Hz first:
 * voice pitch is below 1 kHz, and YIN's cost grows with the square of the sample rate.
 *
 * <h2>Threading</h2>
 * {@link #consume} runs on the audio thread, {@link #drain()} on any other thread.
 */
public final class PitchTracker implements AudioSink {
    public static final double MIN_HZ = 60;
    public static final double MAX_HZ = 500;
    public static final double HOP_SECONDS = 0.01;
    public static final double WINDOW_SECONDS = 0.025;
    public static final double ANALYSIS_RATE = 16_000;
    public static final int MAX_QUEUED = 2000;

    private final ConcurrentLinkedQueue<PitchSample> samples = new ConcurrentLinkedQueue<>();
    private final AtomicInteger queued = new AtomicInteger();

    // Audio thread state
    private int channels = 1;
    private int decimation = 1;
    private double rate;
    private YinPitchDetector detector;
    private double[] history;   // circular: the last detector.requiredSamples() decimated samples
    private int writePos;
    private double[] work;
    private int filled;
    private double accumulator;
    private int accumulated;
    private int hop;
    private int untilNextHop;
    private long decimatedCount;

    public PitchTracker() {
        prepare(new StreamFormat(48_000, 1, 16));
    }

    @Override
    public void prepare(StreamFormat format) {
        channels = format.channels();
        decimation = Math.max(1, (int) Math.floor(format.sampleRate() / ANALYSIS_RATE));
        rate = format.sampleRate() / decimation;
        detector = new YinPitchDetector(rate, MIN_HZ, MAX_HZ, (int) Math.round(WINDOW_SECONDS * rate));
        history = new double[detector.requiredSamples()];
        work = new double[history.length];
        filled = 0;
        writePos = 0;
        accumulator = 0;
        accumulated = 0;
        hop = Math.max(1, (int) Math.round(HOP_SECONDS * rate));
        untilNextHop = hop;
        decimatedCount = 0;
    }

    /** Sample rate the detector works at (after decimation). */
    public double analysisRate() {
        return rate;
    }

    @Override
    public void consume(float[] buffer, int offset, int length) {
        for (int i = offset; i + channels <= offset + length; i += channels) {
            double mono = 0;
            for (int c = 0; c < channels; c++) mono += buffer[i + c];
            // Box-filter decimation: average 'decimation' samples. Crude, but voice has
            // little energy near the new Nyquist and YIN tolerates a bit of aliasing.
            accumulator += mono / channels;
            if (++accumulated < decimation) continue;
            push(accumulator / decimation);
            accumulator = 0;
            accumulated = 0;
        }
    }

    private void push(double sample) {
        history[writePos] = sample;
        writePos = (writePos + 1) % history.length;
        if (filled < history.length) filled++;
        decimatedCount++;

        if (--untilNextHop == 0) {
            untilNextHop = hop;
            if (filled == history.length) {
                // Unroll the circular buffer, oldest sample first.
                int tail = history.length - writePos;
                System.arraycopy(history, writePos, work, 0, tail);
                System.arraycopy(history, 0, work, tail, writePos);
                publish(new PitchSample(decimatedCount / rate, detector.detect(work, 0)));
            }
        }
    }

    private void publish(PitchSample sample) {
        samples.add(sample);
        if (queued.incrementAndGet() > MAX_QUEUED && samples.poll() != null) queued.decrementAndGet();
    }

    /** All samples produced since the last call, oldest first. */
    public List<PitchSample> drain() {
        var result = new ArrayList<PitchSample>();
        PitchSample s;
        while ((s = samples.poll()) != null) {
            queued.decrementAndGet();
            result.add(s);
        }
        return result;
    }
}
