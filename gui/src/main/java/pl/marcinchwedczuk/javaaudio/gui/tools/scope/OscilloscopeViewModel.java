package pl.marcinchwedczuk.javaaudio.gui.tools.scope;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevice;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDeviceException;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevices;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioStream;
import pl.marcinchwedczuk.javaaudio.domain.audio.StreamFormat;
import pl.marcinchwedczuk.javaaudio.domain.scope.ChannelMeasurement;
import pl.marcinchwedczuk.javaaudio.domain.scope.Oscilloscope;
import pl.marcinchwedczuk.javaaudio.domain.scope.ScopeFrame;
import pl.marcinchwedczuk.javaaudio.domain.scope.ScopeInput;
import pl.marcinchwedczuk.javaaudio.domain.scope.ScopeSettings;
import pl.marcinchwedczuk.javaaudio.domain.scope.TriggerEdge;
import pl.marcinchwedczuk.javaaudio.domain.scope.TriggerMode;
import pl.marcinchwedczuk.javaaudio.gui.components.DeviceSelectorViewModel;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiDispatcher;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiTicker;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.ViewModel;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * ViewModel of the Oscilloscope: two input channels, edge trigger, time/div and
 * amplitude/div, Run/Stop, Single capture, Auto set and automatic measurements.
 * Amplitudes are in full-scale units (FS: 1.0 = the loudest sample the input can record).
 */
public class OscilloscopeViewModel implements ViewModel {
    public static final int HORIZONTAL_DIVISIONS = 10;
    public static final int VERTICAL_DIVISIONS = 8;

    /** Seconds per division. */
    public static final List<Double> TIME_PER_DIV = List.of(
            50e-6, 100e-6, 200e-6, 500e-6, 1e-3, 2e-3, 5e-3, 10e-3, 20e-3, 50e-3, 100e-3);
    public static final double DEFAULT_TIME_PER_DIV = 1e-3;

    /** Full-scale units per division; 0.25 makes the screen exactly +-1 FS. */
    public static final List<Double> FS_PER_DIV = List.of(
            0.001, 0.002, 0.005, 0.01, 0.02, 0.05, 0.1, 0.25, 0.5);
    public static final double DEFAULT_FS_PER_DIV = 0.25;

    /** Best first: 96 kHz shows fast waves in more detail. */
    static final List<StreamFormat> FORMATS = List.of(
            new StreamFormat(96_000, 2, 24),
            new StreamFormat(96_000, 2, 16),
            new StreamFormat(48_000, 2, 24),
            new StreamFormat(48_000, 2, 16),
            new StreamFormat(48_000, 1, 24),
            new StreamFormat(48_000, 1, 16),
            new StreamFormat(44_100, 2, 16),
            new StreamFormat(44_100, 1, 16));

    /** Measurement texts are refreshed every this many ticks (about 5 per second), so they are readable. */
    static final int MEASUREMENT_REFRESH_TICKS = 12;
    /** After this many ticks without a new frame the status says we are waiting for a trigger. */
    static final int WAITING_AFTER_TICKS = 30;
    static final double SILENCE_HINT_AFTER_SECONDS = 2;

    public enum Status {
        STOPPED("Stopped"),
        TRIGGERED("Triggered"),
        AUTO("Auto (no trigger)"),
        WAITING("Waiting for trigger"),
        SINGLE_WAITING("Single: waiting for trigger"),
        SINGLE_CAPTURED("Single: captured");

        private final String displayName;

        Status(String displayName) { this.displayName = displayName; }

        public String displayName() { return displayName; }
    }

    /** Measurements of one channel, formatted. */
    public record MeasurementRow(String channel, String frequency, String period, String peakToPeak,
                                 String rms, String dc, String duty) { }

    private final AudioDevices audioDevices;
    private final UiDispatcher uiDispatcher;
    private final UiTicker uiTicker;
    private final DeviceSelectorViewModel inputDevice;

    private final ObjectProperty<Double> timePerDiv = new SimpleObjectProperty<>(this, "timePerDiv", DEFAULT_TIME_PER_DIV);
    private final ObjectProperty<Double> fsPerDiv = new SimpleObjectProperty<>(this, "fsPerDiv", DEFAULT_FS_PER_DIV);
    private final ObjectProperty<TriggerMode> triggerMode = new SimpleObjectProperty<>(this, "triggerMode", TriggerMode.AUTO);
    private final ObjectProperty<TriggerEdge> triggerEdge = new SimpleObjectProperty<>(this, "triggerEdge", TriggerEdge.RISING);
    private final ObjectProperty<Integer> triggerChannel = new SimpleObjectProperty<>(this, "triggerChannel", 0);
    private final DoubleProperty triggerLevel = new SimpleDoubleProperty(this, "triggerLevel", 0);
    private final BooleanProperty channel1Visible = new SimpleBooleanProperty(this, "channel1Visible", true);
    private final BooleanProperty channel2Visible = new SimpleBooleanProperty(this, "channel2Visible", true);

    private final ReadOnlyBooleanWrapper running = new ReadOnlyBooleanWrapper(this, "running", false);
    private final ReadOnlyIntegerWrapper channelCount = new ReadOnlyIntegerWrapper(this, "channelCount", 2);
    private final ReadOnlyObjectWrapper<ScopeFrame> frame = new ReadOnlyObjectWrapper<>(this, "frame");
    private final ReadOnlyObjectWrapper<Status> status = new ReadOnlyObjectWrapper<>(this, "status", Status.STOPPED);
    private final ReadOnlyObjectWrapper<List<MeasurementRow>> measurements =
            new ReadOnlyObjectWrapper<>(this, "measurements", List.of());
    private final ReadOnlyStringWrapper streamFormat = new ReadOnlyStringWrapper(this, "streamFormat", "");
    private final ReadOnlyStringWrapper hint = new ReadOnlyStringWrapper(this, "hint", "");
    private final ReadOnlyStringWrapper errorMessage = new ReadOnlyStringWrapper(this, "errorMessage", "");

    private AudioStream stream;
    private ScopeInput input;
    private Oscilloscope scope;
    private Runnable stopTicker;
    private boolean singleArmed;
    private int ticksSinceFrame;
    private int ticksSinceMeasurement;
    private boolean anySound;

    public OscilloscopeViewModel(AudioDevices audioDevices, UiDispatcher uiDispatcher, UiTicker uiTicker) {
        this.audioDevices = Objects.requireNonNull(audioDevices);
        this.uiDispatcher = Objects.requireNonNull(uiDispatcher);
        this.uiTicker = Objects.requireNonNull(uiTicker);
        this.inputDevice = new DeviceSelectorViewModel(audioDevices::inputDevices);

        inputDevice.selectedDeviceProperty().addListener((obs, o, n) -> {
            if (running.get()) {
                boolean single = singleArmed;
                stopRecording(Status.STOPPED);
                if (single) single(); else start();
            }
        });
        // Choices must not become null (e.g. a ComboBox cleared by the user).
        timePerDiv.addListener((obs, o, n) -> { if (n == null) timePerDiv.set(o); });
        fsPerDiv.addListener((obs, o, n) -> { if (n == null) fsPerDiv.set(o); });
        triggerMode.addListener((obs, o, n) -> { if (n == null) triggerMode.set(o); });
        triggerEdge.addListener((obs, o, n) -> { if (n == null) triggerEdge.set(o); });
        triggerChannel.addListener((obs, o, n) -> {
            if (n == null || n < 0 || n >= channelCount.get()) triggerChannel.set(o == null ? 0 : o);
        });
        triggerLevel.addListener((obs, o, n) -> {
            double v = Math.clamp(n.doubleValue(), -1.0, 1.0);
            if (v != n.doubleValue()) triggerLevel.set(v);
        });
    }

    // --- Properties ---

    public DeviceSelectorViewModel inputDevice() { return inputDevice; }

    public ObjectProperty<Double> timePerDivProperty() { return timePerDiv; }
    public double getTimePerDiv() { return timePerDiv.get(); }
    public void setTimePerDiv(double v) { timePerDiv.set(v); }

    public ObjectProperty<Double> fsPerDivProperty() { return fsPerDiv; }
    public double getFsPerDiv() { return fsPerDiv.get(); }
    public void setFsPerDiv(double v) { fsPerDiv.set(v); }

    public ObjectProperty<TriggerMode> triggerModeProperty() { return triggerMode; }
    public TriggerMode getTriggerMode() { return triggerMode.get(); }
    public void setTriggerMode(TriggerMode m) { triggerMode.set(m); }

    public ObjectProperty<TriggerEdge> triggerEdgeProperty() { return triggerEdge; }
    public TriggerEdge getTriggerEdge() { return triggerEdge.get(); }
    public void setTriggerEdge(TriggerEdge e) { triggerEdge.set(e); }

    /** 0 = CH1 (left), 1 = CH2 (right). */
    public ObjectProperty<Integer> triggerChannelProperty() { return triggerChannel; }
    public int getTriggerChannel() { return triggerChannel.get(); }
    public void setTriggerChannel(int c) { triggerChannel.set(c); }

    /** In FS units, -1..1. */
    public DoubleProperty triggerLevelProperty() { return triggerLevel; }
    public double getTriggerLevel() { return triggerLevel.get(); }
    public void setTriggerLevel(double v) { triggerLevel.set(v); }

    public BooleanProperty channel1VisibleProperty() { return channel1Visible; }
    public BooleanProperty channel2VisibleProperty() { return channel2Visible; }

    public boolean isChannelVisible(int channel) {
        if (channel >= channelCount.get()) return false;
        return channel == 0 ? channel1Visible.get() : channel2Visible.get();
    }

    public ReadOnlyBooleanProperty runningProperty() { return running.getReadOnlyProperty(); }
    public boolean isRunning() { return running.get(); }

    /** Channels of the current (or last) input: 1 or 2. */
    public ReadOnlyIntegerProperty channelCountProperty() { return channelCount.getReadOnlyProperty(); }
    public int getChannelCount() { return channelCount.get(); }

    /** The screen's data; null before the first capture. Kept when stopped. */
    public ReadOnlyObjectProperty<ScopeFrame> frameProperty() { return frame.getReadOnlyProperty(); }
    public ScopeFrame getFrame() { return frame.get(); }

    public ReadOnlyObjectProperty<Status> statusProperty() { return status.getReadOnlyProperty(); }
    public Status getStatus() { return status.get(); }

    public ReadOnlyObjectProperty<List<MeasurementRow>> measurementsProperty() { return measurements.getReadOnlyProperty(); }
    public List<MeasurementRow> getMeasurements() { return measurements.get(); }

    public ReadOnlyStringProperty streamFormatProperty() { return streamFormat.getReadOnlyProperty(); }
    public String getStreamFormat() { return streamFormat.get(); }

    public ReadOnlyStringProperty hintProperty() { return hint.getReadOnlyProperty(); }
    public String getHint() { return hint.get(); }

    public ReadOnlyStringProperty errorMessageProperty() { return errorMessage.getReadOnlyProperty(); }
    public String getErrorMessage() { return errorMessage.get(); }

    public double windowSeconds() {
        return HORIZONTAL_DIVISIONS * getTimePerDiv();
    }

    /** Largest amplitude visible on the screen (half its height). */
    public double screenAmplitude() {
        return VERTICAL_DIVISIONS / 2.0 * getFsPerDiv();
    }

    // --- Screen interaction ---

    /**
     * Text for a point on the screen.
     *
     * @param x 0 = left edge, 1 = right edge
     * @param y 0 = top edge, 1 = bottom edge
     */
    public String readout(double x, double y) {
        double t = (x - 0.5) * windowSeconds();
        double v = (0.5 - y) * 2 * screenAmplitude();
        return "t = " + formatSignedTime(t) + ", " + formatSignedAmplitude(v, getFsPerDiv());
    }

    /** Sets the trigger level to the amplitude at screen height {@code y} (0 = top, 1 = bottom). */
    public void setTriggerLevelFromScreen(double y) {
        setTriggerLevel((0.5 - Math.clamp(y, 0.0, 1.0)) * 2 * screenAmplitude());
    }

    // --- Commands ---

    /** Run / Stop. */
    public void toggleRunning() {
        if (running.get()) stopRecording(Status.STOPPED);
        else start();
    }

    public void start() {
        singleArmed = false;
        if (!running.get() && !openInput()) return;
        status.set(Status.WAITING);
    }

    /** Captures the next triggered screen and stops. */
    public void single() {
        if (!running.get() && !openInput()) return;
        singleArmed = true;
        scope.rearm(scope.recordedFrames());
        status.set(Status.SINGLE_WAITING);
    }

    /**
     * Sets amplitude/div, time/div and trigger to fit the current signal: the louder
     * visible channel fills most of the screen height, about 3 periods across, triggered at its mean.
     */
    public void autoSet() {
        ScopeFrame f = frame.get();
        int best = -1;
        if (f != null) {
            for (int c = 0; c < f.channels(); c++) {
                if (!isChannelVisible(c)) continue;
                if (best < 0 || f.measurements().get(c).peakToPeak() > f.measurements().get(best).peakToPeak()) best = c;
            }
        }
        if (best < 0 || f.measurements().get(best).peakToPeak() < 1e-4) {
            errorMessage.set("Auto set: no signal. Start the scope and feed a signal to the input first.");
            return;
        }
        errorMessage.set("");
        ChannelMeasurement m = f.measurements().get(best);

        double extent = Math.max(Math.abs(m.max()), Math.abs(m.min()));
        double fs = FS_PER_DIV.getLast();
        for (double candidate : FS_PER_DIV) {
            if (extent <= candidate * VERTICAL_DIVISIONS / 2 * 0.9) {
                fs = candidate;
                break;
            }
        }
        setFsPerDiv(fs);

        if (!Double.isNaN(m.frequencyHz())) {
            double time = TIME_PER_DIV.getLast();
            for (double candidate : TIME_PER_DIV) {
                if (candidate * HORIZONTAL_DIVISIONS >= 3 / m.frequencyHz()) {
                    time = candidate;
                    break;
                }
            }
            setTimePerDiv(time);
        }

        setTriggerChannel(best);
        setTriggerLevel(m.mean());
        setTriggerEdge(TriggerEdge.RISING);
        setTriggerMode(TriggerMode.AUTO);
    }

    @Override
    public void close() {
        stopRecording(Status.STOPPED);
        inputDevice.close();
    }

    // --- Internals ---

    void tick() {
        if (scope == null) return;
        ScopeFrame f = scope.poll(currentSettings());
        ticksSinceMeasurement++;

        if (f == null) {
            if (++ticksSinceFrame > WAITING_AFTER_TICKS && !singleArmed) status.set(Status.WAITING);
        } else {
            ticksSinceFrame = 0;
            frame.set(f);
            checkForSound(f);
            if (singleArmed) {
                if (f.triggered()) {
                    singleArmed = false;
                    stopRecording(Status.SINGLE_CAPTURED);
                    return;
                }
            } else {
                status.set(f.triggered() ? Status.TRIGGERED : Status.AUTO);
            }
            if (ticksSinceMeasurement >= MEASUREMENT_REFRESH_TICKS) updateMeasurements();
        }
    }

    private ScopeSettings currentSettings() {
        // Single capture only accepts a real trigger.
        TriggerMode mode = singleArmed ? TriggerMode.NORMAL : getTriggerMode();
        return new ScopeSettings(windowSeconds(), mode, getTriggerEdge(), getTriggerLevel(),
                getTriggerChannel(), Math.max(1e-4, 0.1 * getFsPerDiv()), singleArmed);
    }

    private boolean openInput() {
        AudioDevice device = inputDevice.getSelectedDevice();
        if (device == null) {
            errorMessage.set("No input device selected.");
            return false;
        }
        var newInput = new ScopeInput();
        try {
            stream = audioDevices.openInput(device, FORMATS, newInput,
                    error -> uiDispatcher.dispatch(() -> onRecordingFailed(newInput, error)));
        } catch (AudioDeviceException e) {
            errorMessage.set(e.getMessage());
            return false;
        }
        input = newInput;
        scope = new Oscilloscope(newInput);
        channelCount.set(stream.format().channels());
        if (getTriggerChannel() >= channelCount.get()) setTriggerChannel(0);
        streamFormat.set(stream.format().toString());
        errorMessage.set("");
        hint.set("");
        anySound = false;
        ticksSinceFrame = 0;
        ticksSinceMeasurement = MEASUREMENT_REFRESH_TICKS;
        running.set(true);
        stopTicker = uiTicker.start(this::tick);
        return true;
    }

    private void stopRecording(Status newStatus) {
        if (stopTicker != null) {
            stopTicker.run();
            stopTicker = null;
        }
        if (stream != null) {
            stream.close();
            stream = null;
        }
        input = null;
        scope = null;
        singleArmed = false;
        running.set(false);
        status.set(newStatus);
        updateMeasurements();
    }

    private void onRecordingFailed(ScopeInput failed, Exception error) {
        if (input != failed) return;
        stopRecording(Status.STOPPED);
        errorMessage.set("Recording stopped: " + error.getMessage());
    }

    private void checkForSound(ScopeFrame f) {
        for (ChannelMeasurement m : f.measurements()) {
            if (m.max() != 0 || m.min() != 0) anySound = true;
        }
        double recordedSeconds = scope.recordedFrames() / f.sampleRate();
        if (!anySound && recordedSeconds >= SILENCE_HINT_AFTER_SECONDS) {
            hint.set("The input is completely silent. On macOS, allow microphone access for this app "
                     + "(or the terminal / IDE it runs from) in System Settings > Privacy & Security > "
                     + "Microphone, then restart it.");
        } else if (anySound) {
            hint.set("");
        }
    }

    private void updateMeasurements() {
        ticksSinceMeasurement = 0;
        ScopeFrame f = frame.get();
        if (f == null) {
            measurements.set(List.of());
            return;
        }
        var rows = new ArrayList<MeasurementRow>();
        for (int c = 0; c < f.channels(); c++) {
            if (!isChannelVisible(c)) continue;
            ChannelMeasurement m = f.measurements().get(c);
            boolean periodic = !Double.isNaN(m.frequencyHz());
            rows.add(new MeasurementRow(
                    "CH" + (c + 1),
                    periodic ? formatFrequency(m.frequencyHz()) : "-",
                    periodic ? formatTime(1 / m.frequencyHz()) : "-",
                    String.format(Locale.ROOT, "%.4f FS", m.peakToPeak()),
                    String.format(Locale.ROOT, "%.4f FS", m.rms()),
                    String.format(Locale.ROOT, "%+.4f FS", m.mean()),
                    periodic ? String.format(Locale.ROOT, "%.1f %%", 100 * m.dutyCycle()) : "-"));
        }
        measurements.set(List.copyOf(rows));
    }

    // --- Formatting ---

    static String formatFrequency(double hz) {
        if (hz >= 1000) return String.format(Locale.ROOT, "%.3f kHz", hz / 1000);
        return String.format(Locale.ROOT, "%.2f Hz", hz);
    }

    static String formatTime(double seconds) {
        double a = Math.abs(seconds);
        if (a >= 1) return String.format(Locale.ROOT, "%.3f s", seconds);
        if (a >= 1e-3) return String.format(Locale.ROOT, "%.3f ms", seconds * 1e3);
        return String.format(Locale.ROOT, "%.1f µs", seconds * 1e6);
    }

    static String formatSignedTime(double seconds) {
        return (seconds >= 0 ? "+" : "") + formatTime(seconds);
    }

    /** Division label, e.g. "1 ms" or "50 µs". */
    public static String formatDivision(double seconds) {
        if (seconds >= 1e-3) return trim(seconds * 1e3) + " ms";
        return trim(seconds * 1e6) + " µs";
    }

    public static String formatFsDivision(double fs) {
        return trim(fs) + " FS";
    }

    private static String formatSignedAmplitude(double v, double fsPerDiv) {
        int decimals = fsPerDiv < 0.01 ? 5 : fsPerDiv < 0.1 ? 4 : 3;
        return String.format(Locale.ROOT, "%+." + decimals + "f FS", v);
    }

    private static String trim(double v) {
        String s = String.format(Locale.ROOT, "%.3f", v);
        s = s.replaceAll("0+$", "");
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }
}
