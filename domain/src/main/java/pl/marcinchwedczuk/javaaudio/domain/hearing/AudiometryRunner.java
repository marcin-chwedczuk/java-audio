package pl.marcinchwedczuk.javaaudio.domain.hearing;

import java.util.Objects;
import java.util.random.RandomGenerator;

/**
 * Runs an {@link AudiometryProcedure} in real time: plays tones after random
 * pauses and collects button presses. Time is passed in (nanoseconds, e.g. from
 * {@code System.nanoTime()}), so the runner can be tested with simulated time.
 * <p>
 * Call {@link #tick(long)} regularly (e.g. every frame) and {@link #press(long)}
 * when the listener presses the button.
 */
public final class AudiometryRunner {
    /** Random pause before each tone, so the listener cannot predict it. */
    public static final double MIN_GAP_SECONDS = 1.5;
    public static final double MAX_GAP_SECONDS = 4.0;

    /**
     * How long after the end of a tone a press still counts. Includes reaction time
     * and output latency (audio buffers; up to ~300 ms with Bluetooth).
     */
    public static final double RESPONSE_WINDOW_SECONDS = 1.5;

    /** Presses this soon after a response are treated as a double press and ignored. */
    public static final double DOUBLE_PRESS_GRACE_SECONDS = 0.75;

    private enum State { NOT_STARTED, PAUSE, PRESENTING, DONE }

    private final AudiometryProcedure procedure;
    private final TestTones tones;
    private final RandomGenerator random;

    private State state = State.NOT_STARTED;
    private long pauseEnd;
    private AudiometryProcedure.Trial trial;
    private long trialEnd;
    private long lastResponse = Long.MIN_VALUE;
    private int pressesOutsideTrials = 0;

    public AudiometryRunner(AudiometryProcedure procedure, TestTones tones, RandomGenerator random) {
        this.procedure = Objects.requireNonNull(procedure);
        this.tones = Objects.requireNonNull(tones);
        this.random = Objects.requireNonNull(random);
    }

    public void start(long now) {
        if (state != State.NOT_STARTED) throw new IllegalStateException("Already started");
        schedulePause(now);
    }

    public void tick(long now) {
        switch (state) {
            case PAUSE -> {
                if (now >= pauseEnd) present(now);
            }
            case PRESENTING -> {
                if (now >= trialEnd) finishTrial(now, false);
            }
            default -> { }
        }
    }

    /** The listener pressed "I hear it". */
    public void press(long now) {
        switch (state) {
            case PRESENTING -> finishTrial(now, true);
            case PAUSE -> {
                if (now - lastResponse < seconds(DOUBLE_PRESS_GRACE_SECONDS)) {
                    return;  // double press of the previous response
                }
                // Pressed with no tone: probably guessing the rhythm.
                // Count it and restart the pause so the timing stays unpredictable.
                pressesOutsideTrials++;
                schedulePause(now);
            }
            default -> { }
        }
    }

    public boolean isDone() {
        return state == State.DONE;
    }

    /**
     * Whether a trial is open (a tone or a catch trial was presented and the
     * response window is still open). Never show this to the listener.
     */
    public boolean isAwaitingResponse() {
        return state == State.PRESENTING;
    }

    public AudiometryProcedure procedure() {
        return procedure;
    }

    /** Presses while no tone (and no catch trial) was being presented. */
    public int pressesOutsideTrials() {
        return pressesOutsideTrials;
    }

    private void present(long now) {
        trial = procedure.nextTrial();
        if (!trial.catchTrial()) {
            tones.playBurst(trial.ear(), trial.frequency(), trial.levelDbfs());
        }
        trialEnd = now + seconds(TestToneSource.BURST_SECONDS + RESPONSE_WINDOW_SECONDS);
        state = State.PRESENTING;
    }

    private void finishTrial(long now, boolean heard) {
        procedure.respond(heard);
        trial = null;
        if (heard) {
            // Responded: stop the rest of the burst, so it is not mistaken for the next tone.
            tones.stop();
            lastResponse = now;
        }
        if (procedure.isDone()) {
            tones.stop();
            state = State.DONE;
        } else {
            schedulePause(now);
        }
    }

    private void schedulePause(long now) {
        double gap = MIN_GAP_SECONDS + random.nextDouble() * (MAX_GAP_SECONDS - MIN_GAP_SECONDS);
        pauseEnd = now + seconds(gap);
        state = State.PAUSE;
    }

    static long seconds(double s) {
        return (long) (s * 1_000_000_000L);
    }
}
