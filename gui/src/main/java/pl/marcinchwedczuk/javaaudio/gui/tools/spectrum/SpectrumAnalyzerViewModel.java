package pl.marcinchwedczuk.javaaudio.gui.tools.spectrum;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.ReadOnlyLongProperty;
import javafx.beans.property.ReadOnlyLongWrapper;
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
import pl.marcinchwedczuk.javaaudio.domain.spectrum.ColorMap;
import pl.marcinchwedczuk.javaaudio.domain.spectrum.FrequencyAxis;
import pl.marcinchwedczuk.javaaudio.domain.spectrum.SpectrumAnalyzer;
import pl.marcinchwedczuk.javaaudio.domain.spectrum.SpectrumFrame;
import pl.marcinchwedczuk.javaaudio.domain.spectrum.SpectrumHistory;
import pl.marcinchwedczuk.javaaudio.gui.components.DeviceSelectorViewModel;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiDispatcher;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiTicker;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.ViewModel;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * ViewModel of the Spectrum Analyzer: records from an input device and keeps a
 * history of spectra that the View draws as a spectrogram (time left to right,
 * newest on the right; frequency bottom to top; level as color).
 */
public class SpectrumAnalyzerViewModel implements ViewModel {
    public static final List<Integer> FFT_SIZES = List.of(1024, 2048, 4096, 8192, 16384);
    public static final int DEFAULT_FFT_SIZE = 8192;

    /** Spectrogram scroll speed. */
    public enum Speed {
        SLOW("Slow", 25),
        NORMAL("Normal", 50),
        FAST("Fast", 100);

        private final String displayName;
        private final double columnsPerSecond;

        Speed(String displayName, double columnsPerSecond) {
            this.displayName = displayName;
            this.columnsPerSecond = columnsPerSecond;
        }

        public String displayName() { return displayName; }
        public double columnsPerSecond() { return columnsPerSecond; }
    }

    /** Best first. Mono is enough for analysis, but many interfaces only offer stereo. */
    static final List<StreamFormat> FORMATS = List.of(
            new StreamFormat(48_000, 1, 24),
            new StreamFormat(48_000, 2, 24),
            new StreamFormat(48_000, 1, 16),
            new StreamFormat(48_000, 2, 16),
            new StreamFormat(44_100, 1, 16),
            new StreamFormat(44_100, 2, 16));

    public static final double MIN_FLOOR_DB = -160;
    public static final double MAX_CEILING_DB = 0;
    /** The color scale must span at least this many dB. */
    public static final double MIN_RANGE_DB = 20;

    static final int MAX_HISTORY_FRAMES = 4096;
    static final long MAX_HISTORY_LEVELS = 8L * 1024 * 1024;

    /** Below this the input is exact digital zero: usually a denied microphone permission. */
    static final double DIGITAL_SILENCE_DB = -200;
    static final double SILENCE_HINT_AFTER_SECONDS = 2;

    private final AudioDevices audioDevices;
    private final UiDispatcher uiDispatcher;
    private final UiTicker uiTicker;

    private final DeviceSelectorViewModel inputDevice;

    private final ObjectProperty<Integer> fftSize = new SimpleObjectProperty<>(this, "fftSize", DEFAULT_FFT_SIZE);
    private final ObjectProperty<Speed> speed = new SimpleObjectProperty<>(this, "speed", Speed.NORMAL);
    private final ObjectProperty<FrequencyAxis.Scale> scale =
            new SimpleObjectProperty<>(this, "scale", FrequencyAxis.Scale.LOG);
    private final ObjectProperty<ColorMap> colorMap = new SimpleObjectProperty<>(this, "colorMap", ColorMap.CLASSIC);
    private final DoubleProperty floorDb = new SimpleDoubleProperty(this, "floorDb", -120);
    private final DoubleProperty ceilingDb = new SimpleDoubleProperty(this, "ceilingDb", -20);
    private final BooleanProperty paused = new SimpleBooleanProperty(this, "paused", false);

    private final ReadOnlyBooleanWrapper running = new ReadOnlyBooleanWrapper(this, "running", false);
    private final ReadOnlyDoubleWrapper maxFrequencyHz = new ReadOnlyDoubleWrapper(this, "maxFrequencyHz", 24_000);
    private final ReadOnlyLongWrapper framesAdded = new ReadOnlyLongWrapper(this, "framesAdded", 0);
    private final ReadOnlyLongWrapper historyResets = new ReadOnlyLongWrapper(this, "historyResets", 0);
    private final ReadOnlyStringWrapper streamFormat = new ReadOnlyStringWrapper(this, "streamFormat", "");
    private final ReadOnlyStringWrapper resolution = new ReadOnlyStringWrapper(this, "resolution", "");
    private final ReadOnlyStringWrapper peak = new ReadOnlyStringWrapper(this, "peak", "");
    private final ReadOnlyStringWrapper hint = new ReadOnlyStringWrapper(this, "hint", "");
    private final ReadOnlyStringWrapper errorMessage = new ReadOnlyStringWrapper(this, "errorMessage", "");

    private final SpectrumHistory history = new SpectrumHistory(MAX_HISTORY_FRAMES, MAX_HISTORY_LEVELS);

    private AudioStream stream;
    private SpectrumAnalyzer analyzer;
    private Runnable stopTicker;
    private double sampleRate = 48_000;
    private int framesSinceStart;
    private boolean anySound;

    public SpectrumAnalyzerViewModel(AudioDevices audioDevices, UiDispatcher uiDispatcher, UiTicker uiTicker) {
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
        fftSize.addListener((obs, o, n) -> {
            if (n == null) fftSize.set(o != null ? o : DEFAULT_FFT_SIZE);
            else applySettings();
        });
        speed.addListener((obs, o, n) -> {
            if (n == null) {
                speed.set(o != null ? o : Speed.NORMAL);
                return;
            }
            // The time axis assumes one speed: start a new picture.
            resetHistory();
            applySettings();
        });
        scale.addListener((obs, o, n) -> { if (n == null) scale.set(o); });
        colorMap.addListener((obs, o, n) -> { if (n == null) colorMap.set(o); });

        // Keep floor < ceiling by at least MIN_RANGE_DB.
        floorDb.addListener((obs, o, n) -> {
            double v = Math.clamp(n.doubleValue(), MIN_FLOOR_DB, MAX_CEILING_DB - MIN_RANGE_DB);
            if (v != n.doubleValue()) floorDb.set(v);
            if (ceilingDb.get() < v + MIN_RANGE_DB) ceilingDb.set(v + MIN_RANGE_DB);
        });
        ceilingDb.addListener((obs, o, n) -> {
            double v = Math.clamp(n.doubleValue(), MIN_FLOOR_DB + MIN_RANGE_DB, MAX_CEILING_DB);
            if (v != n.doubleValue()) ceilingDb.set(v);
            if (floorDb.get() > v - MIN_RANGE_DB) floorDb.set(v - MIN_RANGE_DB);
        });

        updateResolution();
    }

    // --- Properties ---

    public DeviceSelectorViewModel inputDevice() { return inputDevice; }

    public ObjectProperty<Integer> fftSizeProperty() { return fftSize; }
    public int getFftSize() { return fftSize.get(); }
    public void setFftSize(int size) { fftSize.set(size); }

    public ObjectProperty<Speed> speedProperty() { return speed; }
    public Speed getSpeed() { return speed.get(); }
    public void setSpeed(Speed s) { speed.set(s); }

    public ObjectProperty<FrequencyAxis.Scale> scaleProperty() { return scale; }
    public FrequencyAxis.Scale getScale() { return scale.get(); }
    public void setScale(FrequencyAxis.Scale s) { scale.set(s); }

    public ObjectProperty<ColorMap> colorMapProperty() { return colorMap; }
    public ColorMap getColorMap() { return colorMap.get(); }
    public void setColorMap(ColorMap c) { colorMap.set(c); }

    /** Level shown with the lowest color. */
    public DoubleProperty floorDbProperty() { return floorDb; }
    public double getFloorDb() { return floorDb.get(); }
    public void setFloorDb(double v) { floorDb.set(v); }

    /** Level shown with the highest color. */
    public DoubleProperty ceilingDbProperty() { return ceilingDb; }
    public double getCeilingDb() { return ceilingDb.get(); }
    public void setCeilingDb(double v) { ceilingDb.set(v); }

    /** While paused, the picture is frozen (new audio is discarded). */
    public BooleanProperty pausedProperty() { return paused; }
    public boolean isPaused() { return paused.get(); }
    public void setPaused(boolean p) { paused.set(p); }

    public ReadOnlyBooleanProperty runningProperty() { return running.getReadOnlyProperty(); }
    public boolean isRunning() { return running.get(); }

    /** Top of the frequency axis: half the sample rate of the input. */
    public ReadOnlyDoubleProperty maxFrequencyHzProperty() { return maxFrequencyHz.getReadOnlyProperty(); }
    public double getMaxFrequencyHz() { return maxFrequencyHz.get(); }

    /** Total frames added to {@link #history()}; the View draws the new ones when it changes. */
    public ReadOnlyLongProperty framesAddedProperty() { return framesAdded.getReadOnlyProperty(); }
    public long getFramesAdded() { return framesAdded.get(); }

    /** Changes when the history is cleared; the View then redraws everything. */
    public ReadOnlyLongProperty historyResetsProperty() { return historyResets.getReadOnlyProperty(); }

    public ReadOnlyStringProperty streamFormatProperty() { return streamFormat.getReadOnlyProperty(); }
    public String getStreamFormat() { return streamFormat.get(); }

    /** Frequency and time resolution of the current FFT size, e.g. "5.9 Hz, 171 ms". */
    public ReadOnlyStringProperty resolutionProperty() { return resolution.getReadOnlyProperty(); }
    public String getResolution() { return resolution.get(); }

    /** Strongest frequency in the newest spectrum. */
    public ReadOnlyStringProperty peakProperty() { return peak.getReadOnlyProperty(); }
    public String getPeak() { return peak.get(); }

    public ReadOnlyStringProperty hintProperty() { return hint.getReadOnlyProperty(); }
    public String getHint() { return hint.get(); }

    public ReadOnlyStringProperty errorMessageProperty() { return errorMessage.getReadOnlyProperty(); }
    public String getErrorMessage() { return errorMessage.get(); }

    /** Recent spectra, newest first: one per spectrogram column. */
    public SpectrumHistory history() { return history; }

    public FrequencyAxis frequencyAxis() {
        return new FrequencyAxis(scale.get(), maxFrequencyHz.get());
    }

    /** Maps a level to {@code [0, 1]} on the color scale. */
    public double normalize(double levelDb) {
        return (levelDb - floorDb.get()) / (ceilingDb.get() - floorDb.get());
    }

    /** Seconds represented by one spectrogram column. */
    public double secondsPerColumn() {
        return 1.0 / speed.get().columnsPerSecond();
    }

    /** Text for the mouse position: frequency, and level when the column has data. */
    public String readout(int columnFromNewest, double positionOnAxis) {
        double hz = frequencyAxis().toFrequency(positionOnAxis);
        var text = new StringBuilder(formatHz(hz));
        if (columnFromNewest >= 0 && columnFromNewest < history.size()) {
            double level = history.fromNewest(columnFromNewest).levelAt(hz);
            text.append(String.format(Locale.ROOT, ", %.1f dBFS", level));
        }
        if (columnFromNewest > 0) {
            text.append(String.format(Locale.ROOT, ", %.2f s ago", columnFromNewest * secondsPerColumn()));
        }
        return text.toString();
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

        var newAnalyzer = new SpectrumAnalyzer(currentSettings());
        try {
            stream = audioDevices.openInput(device, FORMATS, newAnalyzer,
                    error -> uiDispatcher.dispatch(() -> onRecordingFailed(newAnalyzer, error)));
        } catch (AudioDeviceException e) {
            errorMessage.set(e.getMessage());
            return;
        }
        analyzer = newAnalyzer;

        errorMessage.set("");
        hint.set("");
        framesSinceStart = 0;
        anySound = false;
        streamFormat.set(stream.format().toString());
        if (stream.format().sampleRate() != sampleRate) {
            sampleRate = stream.format().sampleRate();
            maxFrequencyHz.set(sampleRate / 2);
            resetHistory();
        }
        updateResolution();
        running.set(true);
        stopTicker = uiTicker.start(this::tick);
    }

    public void clear() {
        resetHistory();
        peak.set("");
    }

    @Override
    public void close() {
        stopRecording();
        inputDevice.close();
    }

    // --- Internals ---

    private void stopRecording() {
        if (stopTicker != null) {
            stopTicker.run();
            stopTicker = null;
        }
        if (stream != null) {
            stream.close();
            stream = null;
        }
        analyzer = null;
        running.set(false);
    }

    void tick() {
        if (analyzer == null) return;
        List<SpectrumFrame> frames = analyzer.drain();
        if (frames.isEmpty()) return;

        for (SpectrumFrame f : frames) {
            framesSinceStart++;
            if (f.peak(0, f.nyquistHz()).levelDb() > DIGITAL_SILENCE_DB) anySound = true;
        }
        if (!anySound && framesSinceStart * secondsPerColumn() >= SILENCE_HINT_AFTER_SECONDS) {
            hint.set("The input is completely silent. On macOS, allow microphone access for this app "
                     + "(or the terminal / IDE it runs from) in System Settings > Privacy & Security > "
                     + "Microphone, then restart it.");
        } else if (anySound) {
            hint.set("");
        }

        if (paused.get()) return;

        for (SpectrumFrame f : frames) history.add(f);
        framesAdded.set(framesAdded.get() + frames.size());

        SpectrumFrame newest = frames.getLast();
        var p = newest.peak(FrequencyAxis.LOG_MIN_HZ, newest.nyquistHz());
        peak.set(p.levelDb() <= DIGITAL_SILENCE_DB ? "Peak: -"
                : String.format(Locale.ROOT, "Peak: %s, %.1f dBFS", formatHz(p.frequencyHz()), p.levelDb()));
    }

    private void onRecordingFailed(SpectrumAnalyzer failed, Exception error) {
        if (analyzer != failed) return;  // an old stream
        stopRecording();
        errorMessage.set("Recording stopped: " + error.getMessage());
    }

    private void applySettings() {
        if (analyzer != null) analyzer.setSettings(currentSettings());
        updateResolution();
    }

    private SpectrumAnalyzer.Settings currentSettings() {
        return new SpectrumAnalyzer.Settings(fftSize.get(), speed.get().columnsPerSecond());
    }

    private void updateResolution() {
        int n = fftSize.get();
        resolution.set(String.format(Locale.ROOT, "%.1f Hz, %.0f ms", sampleRate / n, 1000.0 * n / sampleRate));
    }

    private void resetHistory() {
        history.clear();
        historyResets.set(historyResets.get() + 1);
    }

    static String formatHz(double hz) {
        if (hz >= 1000) return String.format(Locale.ROOT, "%.2f kHz", hz / 1000);
        return String.format(Locale.ROOT, "%.1f Hz", hz);
    }
}
