package pl.marcinchwedczuk.javaaudio.gui.tools.pitch;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.ReadOnlyLongProperty;
import javafx.beans.property.ReadOnlyLongWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevice;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDeviceException;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevices;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioStream;
import pl.marcinchwedczuk.javaaudio.domain.audio.StreamFormat;
import pl.marcinchwedczuk.javaaudio.domain.pitch.Notes;
import pl.marcinchwedczuk.javaaudio.domain.pitch.PitchSample;
import pl.marcinchwedczuk.javaaudio.domain.pitch.PitchSmoother;
import pl.marcinchwedczuk.javaaudio.domain.pitch.PitchStatistics;
import pl.marcinchwedczuk.javaaudio.domain.pitch.PitchTracker;
import pl.marcinchwedczuk.javaaudio.domain.pitch.VoiceRange;
import pl.marcinchwedczuk.javaaudio.gui.components.DeviceSelectorViewModel;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiDispatcher;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiTicker;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.ViewModel;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * ViewModel of the Voice Pitch analyzer: a meter (smoothed pitch), a trace of the
 * last seconds and session statistics.
 */
public class VoicePitchViewModel implements ViewModel {
    /** Pitch range of the meter (log scale). */
    public static final double GAUGE_MIN_HZ = 60;
    public static final double GAUGE_MAX_HZ = 300;

    /** Pitch range and length of the trace. */
    public static final double TRACE_MIN_HZ = 50;
    public static final double TRACE_MAX_HZ = 450;
    public static final double TRACE_SECONDS = 10;

    static final List<StreamFormat> FORMATS = List.of(
            new StreamFormat(48_000, 1, 24),
            new StreamFormat(48_000, 2, 24),
            new StreamFormat(48_000, 1, 16),
            new StreamFormat(48_000, 2, 16),
            new StreamFormat(44_100, 1, 16),
            new StreamFormat(44_100, 2, 16));

    /** How often the statistics texts are refreshed (sorting the session is not free). */
    static final double STATS_REFRESH_SECONDS = 0.25;

    static final double DIGITAL_SILENCE_DB = -200;
    static final double SILENCE_HINT_AFTER_SECONDS = 2;
    /** Input level meter range. */
    static final double LEVEL_FLOOR_DB = -60;

    /** One point of the trace; {@code hz} is NaN where there was no voiced pitch. */
    public record TracePoint(double timeSeconds, double hz) { }

    private final AudioDevices audioDevices;
    private final UiDispatcher uiDispatcher;
    private final UiTicker uiTicker;
    private final DeviceSelectorViewModel inputDevice;

    private final ReadOnlyBooleanWrapper running = new ReadOnlyBooleanWrapper(this, "running", false);
    private final ReadOnlyDoubleWrapper pitchHz = new ReadOnlyDoubleWrapper(this, "pitchHz", Double.NaN);
    private final ReadOnlyStringWrapper pitchText = new ReadOnlyStringWrapper(this, "pitchText", "-");
    private final ReadOnlyStringWrapper noteText = new ReadOnlyStringWrapper(this, "noteText", "");
    private final ReadOnlyObjectWrapper<VoiceRange> range = new ReadOnlyObjectWrapper<>(this, "range");
    private final ReadOnlyDoubleWrapper inputLevel = new ReadOnlyDoubleWrapper(this, "inputLevel", 0);
    private final ReadOnlyLongWrapper traceVersion = new ReadOnlyLongWrapper(this, "traceVersion", 0);

    private final ReadOnlyStringWrapper voicedTime = new ReadOnlyStringWrapper(this, "voicedTime", "0.0 s");
    private final ReadOnlyStringWrapper median = new ReadOnlyStringWrapper(this, "median", "-");
    private final ReadOnlyStringWrapper spread = new ReadOnlyStringWrapper(this, "spread", "-");
    private final ReadOnlyDoubleWrapper maleShare = new ReadOnlyDoubleWrapper(this, "maleShare", 0);
    private final ReadOnlyDoubleWrapper androgynousShare = new ReadOnlyDoubleWrapper(this, "androgynousShare", 0);
    private final ReadOnlyDoubleWrapper femaleShare = new ReadOnlyDoubleWrapper(this, "femaleShare", 0);

    private final ReadOnlyStringWrapper hint = new ReadOnlyStringWrapper(this, "hint", "");
    private final ReadOnlyStringWrapper errorMessage = new ReadOnlyStringWrapper(this, "errorMessage", "");

    private final PitchSmoother smoother = new PitchSmoother();
    private final PitchStatistics statistics = new PitchStatistics(PitchTracker.HOP_SECONDS);
    private final ArrayDeque<TracePoint> trace = new ArrayDeque<>();
    private double now = 0;          // seconds of audio in the current recording
    private double timeOffset = 0;   // keeps the trace time continuous across Stop/Start
    private double lastStatsRefresh = Double.NEGATIVE_INFINITY;

    private AudioStream stream;
    private PitchTracker tracker;
    private Runnable stopTicker;
    private boolean anySound;
    private double recordingStart;

    public VoicePitchViewModel(AudioDevices audioDevices, UiDispatcher uiDispatcher, UiTicker uiTicker) {
        this.audioDevices = Objects.requireNonNull(audioDevices);
        this.uiDispatcher = Objects.requireNonNull(uiDispatcher);
        this.uiTicker = Objects.requireNonNull(uiTicker);
        this.inputDevice = new DeviceSelectorViewModel(audioDevices::inputDevices);

        inputDevice.selectedDeviceProperty().addListener((obs, o, n) -> {
            if (running.get()) {
                stopRecording();
                start();
            }
        });
    }

    // --- Properties ---

    public DeviceSelectorViewModel inputDevice() { return inputDevice; }

    public ReadOnlyBooleanProperty runningProperty() { return running.getReadOnlyProperty(); }
    public boolean isRunning() { return running.get(); }

    /** Smoothed pitch for the meter; NaN when there is nothing to show. */
    public ReadOnlyDoubleProperty pitchHzProperty() { return pitchHz.getReadOnlyProperty(); }
    public double getPitchHz() { return pitchHz.get(); }

    public ReadOnlyStringProperty pitchTextProperty() { return pitchText.getReadOnlyProperty(); }
    public String getPitchText() { return pitchText.get(); }

    public ReadOnlyStringProperty noteTextProperty() { return noteText.getReadOnlyProperty(); }
    public String getNoteText() { return noteText.get(); }

    /** Range of the current pitch; null when there is none. */
    public ReadOnlyObjectProperty<VoiceRange> rangeProperty() { return range.getReadOnlyProperty(); }
    public VoiceRange getRange() { return range.get(); }

    /** Input level in [0, 1] ({@value #LEVEL_FLOOR_DB} dBFS .. 0 dBFS). */
    public ReadOnlyDoubleProperty inputLevelProperty() { return inputLevel.getReadOnlyProperty(); }
    public double getInputLevel() { return inputLevel.get(); }

    /** Changes whenever {@link #trace()} changes. */
    public ReadOnlyLongProperty traceVersionProperty() { return traceVersion.getReadOnlyProperty(); }

    public ReadOnlyStringProperty voicedTimeProperty() { return voicedTime.getReadOnlyProperty(); }
    public String getVoicedTime() { return voicedTime.get(); }

    public ReadOnlyStringProperty medianProperty() { return median.getReadOnlyProperty(); }
    public String getMedian() { return median.get(); }

    /** 10th-90th percentile of the session. */
    public ReadOnlyStringProperty spreadProperty() { return spread.getReadOnlyProperty(); }
    public String getSpread() { return spread.get(); }

    public ReadOnlyDoubleProperty maleShareProperty() { return maleShare.getReadOnlyProperty(); }
    public ReadOnlyDoubleProperty androgynousShareProperty() { return androgynousShare.getReadOnlyProperty(); }
    public ReadOnlyDoubleProperty femaleShareProperty() { return femaleShare.getReadOnlyProperty(); }

    public double getShare(VoiceRange r) {
        return switch (r) {
            case MALE -> maleShare.get();
            case ANDROGYNOUS -> androgynousShare.get();
            case FEMALE -> femaleShare.get();
        };
    }

    public ReadOnlyStringProperty hintProperty() { return hint.getReadOnlyProperty(); }
    public String getHint() { return hint.get(); }

    public ReadOnlyStringProperty errorMessageProperty() { return errorMessage.getReadOnlyProperty(); }
    public String getErrorMessage() { return errorMessage.get(); }

    /** Points of the last {@link #TRACE_SECONDS} seconds, oldest first. */
    public List<TracePoint> trace() {
        return Collections.unmodifiableList(List.copyOf(trace));
    }

    /** Time of the newest trace point (the right edge of the trace). */
    public double traceNow() {
        return timeOffset + now;
    }

    // --- Commands ---

    public void toggleRunning() {
        if (running.get()) stopRecording();
        else start();
    }

    public void start() {
        if (running.get()) return;
        AudioDevice device = inputDevice.getSelectedDevice();
        if (device == null) {
            errorMessage.set("No input device selected.");
            return;
        }

        var newTracker = new PitchTracker();
        try {
            stream = audioDevices.openInput(device, FORMATS, newTracker,
                    error -> uiDispatcher.dispatch(() -> onRecordingFailed(newTracker, error)));
        } catch (AudioDeviceException e) {
            errorMessage.set(e.getMessage());
            return;
        }
        tracker = newTracker;
        // Continue the trace time line after the previous recording.
        timeOffset += now;
        now = 0;
        recordingStart = timeOffset;
        smoother.reset();
        anySound = false;
        errorMessage.set("");
        hint.set("");
        running.set(true);
        stopTicker = uiTicker.start(this::tick);
    }

    /** Clears the session statistics and the trace. */
    public void reset() {
        statistics.reset();
        trace.clear();
        traceVersion.set(traceVersion.get() + 1);
        lastStatsRefresh = Double.NEGATIVE_INFINITY;
        refreshStatistics();
    }

    @Override
    public void close() {
        stopRecording();
        inputDevice.close();
    }

    // --- Internals ---

    void tick() {
        if (tracker == null) return;
        List<PitchSample> samples = tracker.drain();
        if (samples.isEmpty()) return;

        double maxLevel = Double.NEGATIVE_INFINITY;
        for (PitchSample s : samples) {
            now = s.timeSeconds();
            double filtered = smoother.update(s);
            statistics.add(filtered);
            trace.addLast(new TracePoint(traceNow(), filtered));
            maxLevel = Math.max(maxLevel, s.estimate().levelDb());
            if (s.estimate().levelDb() > DIGITAL_SILENCE_DB) anySound = true;
        }
        while (!trace.isEmpty() && trace.getFirst().timeSeconds() < traceNow() - TRACE_SECONDS) {
            trace.removeFirst();
        }
        traceVersion.set(traceVersion.get() + 1);

        inputLevel.set(Math.clamp((maxLevel - LEVEL_FLOOR_DB) / -LEVEL_FLOOR_DB, 0.0, 1.0));
        updatePitch(smoother.displayHz());

        if (!anySound && traceNow() - recordingStart >= SILENCE_HINT_AFTER_SECONDS) {
            hint.set("The input is completely silent. On macOS, allow microphone access for this app "
                     + "(or the terminal / IDE it runs from) in System Settings > Privacy & Security > "
                     + "Microphone, then restart it.");
        } else if (anySound) {
            hint.set("");
        }

        if (traceNow() - lastStatsRefresh >= STATS_REFRESH_SECONDS) {
            lastStatsRefresh = traceNow();
            refreshStatistics();
        }
    }

    private void updatePitch(double hz) {
        pitchHz.set(hz);
        if (Double.isNaN(hz)) {
            pitchText.set("-");
            noteText.set("");
            range.set(null);
        } else {
            pitchText.set(String.format(Locale.ROOT, "%.0f Hz", hz));
            noteText.set(Notes.name(hz));
            range.set(VoiceRange.of(hz));
        }
    }

    private void refreshStatistics() {
        voicedTime.set(String.format(Locale.ROOT, "%.1f s", statistics.voicedSeconds()));
        if (statistics.isEmpty()) {
            median.set("-");
            spread.set("-");
        } else {
            double m = statistics.medianHz();
            median.set(String.format(Locale.ROOT, "%.0f Hz (%s)", m, Notes.name(m)));
            spread.set(String.format(Locale.ROOT, "%.0f - %.0f Hz",
                    statistics.percentileHz(10), statistics.percentileHz(90)));
        }
        var shares = statistics.rangeShares();
        maleShare.set(shares.get(VoiceRange.MALE));
        androgynousShare.set(shares.get(VoiceRange.ANDROGYNOUS));
        femaleShare.set(shares.get(VoiceRange.FEMALE));
    }

    private void stopRecording() {
        if (stopTicker != null) {
            stopTicker.run();
            stopTicker = null;
        }
        if (stream != null) {
            stream.close();
            stream = null;
        }
        tracker = null;
        running.set(false);
        inputLevel.set(0);
        updatePitch(Double.NaN);
        refreshStatistics();
    }

    private void onRecordingFailed(PitchTracker failed, Exception error) {
        if (tracker != failed) return;
        stopRecording();
        errorMessage.set("Recording stopped: " + error.getMessage());
    }
}
