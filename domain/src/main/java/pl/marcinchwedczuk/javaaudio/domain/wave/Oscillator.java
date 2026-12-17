package pl.marcinchwedczuk.javaaudio.domain.wave;

import pl.marcinchwedczuk.javaaudio.domain.audio.AudioSource;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Wavetable oscillator: plays a {@link Wavetable} at a given frequency.
 *
 * <h2>Threading</h2>
 * {@link #render} is called by a single audio thread. The setters may be called
 * from any thread (e.g. the UI thread); changes are picked up by the next render.
 *
 * <h2>Click-free changes</h2>
 * <ul>
 *     <li>Frequency changes keep the phase continuous.</li>
 *     <li>A new wavetable is swapped in only at the start of a new cycle.</li>
 *     <li>Gain changes (including start/stop: gain 0 -> 1 -> 0) are ramped
 *     linearly over {@link #GAIN_RAMP_SECONDS}.</li>
 * </ul>
 */
public final class Oscillator implements AudioSource {
    public static final double GAIN_RAMP_SECONDS = 0.005;

    private final double sampleRate;
    private final double gainStep;

    // Written by any thread, read by the audio thread.
    private final AtomicReference<Wavetable> pendingWavetable = new AtomicReference<>();
    private volatile double frequency;
    private volatile double targetGain;

    // Audio thread state.
    private Wavetable wavetable;
    private double phase = 0.0;
    private double gain = 0.0;

    /**
     * Creates a silent oscillator (gain 0). Call {@link #setGain(double)} to start it.
     */
    public Oscillator(double sampleRate, Wavetable wavetable, double frequency) {
        if (!(sampleRate > 0)) {
            throw new IllegalArgumentException("sampleRate must be > 0");
        }
        this.sampleRate = sampleRate;
        this.gainStep = 1.0 / (GAIN_RAMP_SECONDS * sampleRate);
        this.wavetable = Objects.requireNonNull(wavetable);
        setFrequency(frequency);
    }

    public double sampleRate() {
        return sampleRate;
    }

    /** Frequency in Hz, clamped to {@code [0, sampleRate / 2]}. */
    public void setFrequency(double hz) {
        if (Double.isNaN(hz)) throw new IllegalArgumentException("NaN frequency");
        this.frequency = Math.clamp(hz, 0.0, sampleRate / 2);
    }

    public double frequency() {
        return frequency;
    }

    /** Target gain in {@code [0, 1]}, reached after a short ramp. */
    public void setGain(double gain) {
        if (Double.isNaN(gain)) throw new IllegalArgumentException("NaN gain");
        this.targetGain = Math.clamp(gain, 0.0, 1.0);
    }

    public double targetGain() {
        return targetGain;
    }

    /** Wavetable to use from the next cycle on. */
    public void setWavetable(Wavetable wavetable) {
        pendingWavetable.set(Objects.requireNonNull(wavetable));
    }

    /**
     * Whether the output is completely silent: gain has ramped down to zero
     * and stays there. Used to stop playback only after the fade-out.
     * Call only from the audio thread (the one calling {@link #render}).
     */
    @Override
    public boolean isSilent() {
        return gain == 0.0 && targetGain == 0.0;
    }

    /** Fills {@code buffer[offset .. offset + length)} with mono samples in {@code [-1, 1]}. */
    @Override
    public void render(float[] buffer, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, buffer.length);

        double increment = frequency / sampleRate;
        double target = targetGain;

        for (int i = offset; i < offset + length; i++) {
            if (gain < target) {
                gain = Math.min(target, gain + gainStep);
            } else if (gain > target) {
                gain = Math.max(target, gain - gainStep);
            }

            buffer[i] = (float) (wavetable.valueAt(phase) * gain);

            phase += increment;
            if (phase >= 1.0) {
                phase -= Math.floor(phase);
                swapPendingWavetable();
            }
        }

        // While silent there is nothing to click, swap right away.
        if (gain == 0.0) {
            swapPendingWavetable();
        }
    }

    private void swapPendingWavetable() {
        Wavetable pending = pendingWavetable.getAndSet(null);
        if (pending != null) {
            wavetable = pending;
        }
    }
}
