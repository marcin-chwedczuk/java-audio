package pl.marcinchwedczuk.javaaudio.domain.hearing;

import pl.marcinchwedczuk.javaaudio.domain.audio.AudioSource;
import pl.marcinchwedczuk.javaaudio.domain.audio.StreamFormat;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Audio source for hearing tests: exact sine tones (computed with {@code Math.sin},
 * no wavetable, so no distortion products) in one ear or both.
 * <p>
 * Every tone starts and ends with a {@value #RAMP_SECONDS}-second raised-cosine ramp.
 * Abrupt starts would produce a broadband click that is audible even when the tone
 * itself is not, which would invalidate the test.
 *
 * <h2>Threading</h2>
 * The {@code play*} / {@link #stop()} methods may be called from any thread; the new
 * tone starts at the next audio buffer, after the current one has faded out.
 * {@link #currentFrequency()} and {@link #isIdle()} can be read from any thread.
 */
public final class TestToneSource implements AudioSource, TestTones {
    public static final double RAMP_SECONDS = 0.025;

    /** Pulsed tone: 3 pulses of 250 ms with 250 ms pauses (easier to detect, not confused with tinnitus). */
    public static final int BURST_PULSES = 3;
    public static final double BURST_PULSE_SECONDS = 0.25;
    public static final double BURST_PAUSE_SECONDS = 0.25;
    public static final double BURST_SECONDS =
            BURST_PULSES * BURST_PULSE_SECONDS + (BURST_PULSES - 1) * BURST_PAUSE_SECONDS;

    // ------------------------------------------------------------------
    // Commands
    // ------------------------------------------------------------------

    private sealed interface Tone permits Burst, Steady, Sweep { }

    private record Burst(Ear ear, double frequency, double amplitude) implements Tone { }

    /** Plays until stopped. {@code ear == null} means both ears. */
    private record Steady(Ear ear, double frequency, double amplitude) implements Tone { }

    /** Logarithmic sweep from {@code fromHz} to {@code toHz}; ends at {@code toHz}. */
    private record Sweep(Ear ear, double fromHz, double toHz, double octavesPerSecond, double amplitude)
            implements Tone {
        double durationSeconds() {
            return Math.abs(Math.log(toHz / fromHz) / Math.log(2)) / octavesPerSecond;
        }

        double frequencyAt(double t) {
            double octaves = Math.min(t, durationSeconds()) * octavesPerSecond;
            return toHz >= fromHz ? fromHz * Math.pow(2, octaves) : fromHz / Math.pow(2, octaves);
        }
    }

    private static final Object STOP = new Object();

    // Written by any thread, consumed by the audio thread.
    private final AtomicReference<Object> pending = new AtomicReference<>();

    // Readable from any thread.
    private volatile double currentFrequency = 0;
    private volatile boolean idle = true;

    // Audio thread state.
    private double sampleRate = 48_000;
    private int channels = 2;
    private Tone tone;            // null = silence
    private long toneSample;      // samples since the tone started
    private double phase;         // radians
    private boolean releasing;    // fading out the current tone
    private double releaseGain;
    private Object afterRelease;  // tone (or STOP) to start after the fade-out

    @Override
    public void prepare(StreamFormat format) {
        this.sampleRate = format.sampleRate();
        this.channels = format.channels();
    }

    // ------------------------------------------------------------------
    // Commands (any thread)
    // ------------------------------------------------------------------

    /** Plays a pulsed tone ({@link #BURST_SECONDS} long) in one ear. */
    @Override
    public void playBurst(Ear ear, double frequency, double levelDbfs) {
        pending.set(new Burst(ear, frequency, Levels.amplitude(levelDbfs)));
    }

    /** Plays a continuous tone until {@link #stop()}; {@code ear == null} = both ears. */
    public void playSteady(Ear ear, double frequency, double levelDbfs) {
        pending.set(new Steady(ear, frequency, Levels.amplitude(levelDbfs)));
    }

    /** Sweeps the frequency logarithmically from {@code fromHz} to {@code toHz}, then stops. */
    @Override
    public void playSweep(Ear ear, double fromHz, double toHz, double octavesPerSecond, double levelDbfs) {
        pending.set(new Sweep(ear, fromHz, toHz, octavesPerSecond, Levels.amplitude(levelDbfs)));
    }

    /** Fades out whatever is playing. */
    @Override
    public void stop() {
        pending.set(STOP);
    }

    /** Frequency being played right now (as of the last rendered buffer), 0 when idle. */
    public double currentFrequency() {
        return currentFrequency;
    }

    /** Whether nothing is playing (as of the last rendered buffer). */
    public boolean isIdle() {
        return idle;
    }

    // ------------------------------------------------------------------
    // Audio thread
    // ------------------------------------------------------------------

    @Override
    public boolean isSilent() {
        return tone == null && pending.get() == null;
    }

    @Override
    public void render(float[] buffer, int offset, int length) {
        Object command = pending.getAndSet(null);
        if (command != null) {
            if (tone != null) {
                // Fade out the current tone first, then switch.
                if (!releasing) {
                    releasing = true;
                    releaseGain = 1.0;
                }
                afterRelease = command;
            } else {
                start(command);
            }
        }

        double rampStep = 1.0 / (RAMP_SECONDS * sampleRate);
        int frames = length / channels;

        for (int f = 0; f < frames; f++) {
            int base = offset + f * channels;
            for (int c = 0; c < channels; c++) buffer[base + c] = 0f;

            if (tone == null) continue;

            double t = toneSample / sampleRate;
            double env = envelope(tone, t);
            if (env < 0) {  // tone finished
                tone = null;
                if (releasing) finishRelease();
                continue;
            }
            if (releasing) {
                env *= releaseGain;
                releaseGain -= rampStep;
            }

            double value = amplitudeOf(tone) * env * Math.sin(phase);
            Ear ear = earOf(tone);
            if (channels == 1 || ear == null) {
                for (int c = 0; c < channels; c++) buffer[base + c] = (float) value;
            } else {
                buffer[base + ear.channel()] = (float) value;
            }

            double freq = frequencyAt(tone, t);
            phase += 2 * Math.PI * freq / sampleRate;
            if (phase > 2 * Math.PI) phase -= 2 * Math.PI;
            toneSample++;

            if (releasing && releaseGain <= 0) {
                tone = null;
                finishRelease();
            }
        }

        currentFrequency = tone == null ? 0 : frequencyAt(tone, toneSample / sampleRate);
        idle = tone == null;
    }

    private void finishRelease() {
        releasing = false;
        Object next = afterRelease;
        afterRelease = null;
        if (next != null) start(next);
    }

    private void start(Object command) {
        if (command == STOP) {
            tone = null;
        } else {
            tone = (Tone) command;
            toneSample = 0;
            phase = 0;
        }
    }

    /** Envelope in [0, 1] at time {@code t}, or -1 when the tone has finished. */
    private static double envelope(Tone tone, double t) {
        return switch (tone) {
            case Burst b -> {
                if (t >= BURST_SECONDS) yield -1;
                double period = BURST_PULSE_SECONDS + BURST_PAUSE_SECONDS;
                int pulse = (int) (t / period);
                double within = t - pulse * period;
                if (within >= BURST_PULSE_SECONDS) yield 0;
                yield ramp(Math.min(within, BURST_PULSE_SECONDS - within));
            }
            case Steady s -> ramp(t);
            case Sweep s -> {
                double d = s.durationSeconds();
                if (t >= d) yield -1;
                yield ramp(Math.min(t, d - t));
            }
        };
    }

    /** Raised-cosine ramp: 0 at {@code t = 0}, 1 from {@code t = RAMP_SECONDS} on. */
    private static double ramp(double t) {
        if (t >= RAMP_SECONDS) return 1;
        if (t <= 0) return 0;
        return 0.5 - 0.5 * Math.cos(Math.PI * t / RAMP_SECONDS);
    }

    private static double frequencyAt(Tone tone, double t) {
        return switch (tone) {
            case Burst b -> b.frequency();
            case Steady s -> s.frequency();
            case Sweep s -> s.frequencyAt(t);
        };
    }

    private static double amplitudeOf(Tone tone) {
        return switch (tone) {
            case Burst b -> b.amplitude();
            case Steady s -> s.amplitude();
            case Sweep s -> s.amplitude();
        };
    }

    private static Ear earOf(Tone tone) {
        return switch (tone) {
            case Burst b -> b.ear();
            case Steady s -> s.ear();
            case Sweep s -> s.ear();
        };
    }
}
