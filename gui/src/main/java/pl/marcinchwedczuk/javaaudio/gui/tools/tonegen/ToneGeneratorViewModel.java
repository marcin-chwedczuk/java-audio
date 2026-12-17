package pl.marcinchwedczuk.javaaudio.gui.tools.tonegen;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevice;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDeviceException;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevices;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioStream;
import pl.marcinchwedczuk.javaaudio.domain.wave.Interpolation;
import pl.marcinchwedczuk.javaaudio.domain.wave.Oscillator;
import pl.marcinchwedczuk.javaaudio.domain.wave.WavePreset;
import pl.marcinchwedczuk.javaaudio.domain.wave.WaveShape;
import pl.marcinchwedczuk.javaaudio.domain.wave.Wavetable;
import pl.marcinchwedczuk.javaaudio.gui.components.DeviceSelectorViewModel;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiDispatcher;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.ViewModel;

import java.util.Objects;

/**
 * ViewModel of the Tone Generator: an editable single-cycle wave played
 * at a chosen frequency and volume on a chosen output device.
 */
public class ToneGeneratorViewModel implements ViewModel {
    public static final double MIN_FREQUENCY = 20.0;
    public static final double MAX_FREQUENCY = 20_000.0;
    public static final double DEFAULT_FREQUENCY = 440.0;
    public static final double DEFAULT_VOLUME = 0.25;

    private final AudioDevices audioDevices;
    private final UiDispatcher uiDispatcher;
    private final DeviceSelectorViewModel outputDevice;

    private final ReadOnlyObjectWrapper<WaveShape> shape =
            new ReadOnlyObjectWrapper<>(this, "shape");
    /** Preset the shape came from, {@code null} once the shape is edited ("Custom"). */
    private final ObjectProperty<WavePreset> preset =
            new SimpleObjectProperty<>(this, "preset");
    private final ObjectProperty<Interpolation> interpolation =
            new SimpleObjectProperty<>(this, "interpolation");
    private final DoubleProperty frequency =
            new SimpleDoubleProperty(this, "frequency", DEFAULT_FREQUENCY);
    /** Volume, {@code 0.0} to {@code 1.0}. */
    private final DoubleProperty volume =
            new SimpleDoubleProperty(this, "volume", DEFAULT_VOLUME);
    private final ReadOnlyBooleanWrapper playing =
            new ReadOnlyBooleanWrapper(this, "playing", false);
    private final ReadOnlyStringWrapper errorMessage =
            new ReadOnlyStringWrapper(this, "errorMessage", "");

    // Non-null only while playing. A new oscillator per play() call, because
    // the previous stream may still be fading out using its own oscillator.
    private Oscillator oscillator;
    private AudioStream stream;

    /** Guards against reacting to our own property updates. */
    private boolean updatingShape = false;

    public ToneGeneratorViewModel(AudioDevices audioDevices, UiDispatcher uiDispatcher) {
        this.audioDevices = Objects.requireNonNull(audioDevices);
        this.uiDispatcher = Objects.requireNonNull(uiDispatcher);
        this.outputDevice = new DeviceSelectorViewModel(audioDevices::outputDevices);

        setShape(WavePreset.SINE.shape(), WavePreset.SINE);

        preset.addListener((obs, oldPreset, newPreset) -> {
            if (!updatingShape && newPreset != null) {
                setShape(newPreset.shape(), newPreset);
            }
        });
        interpolation.addListener((obs, oldValue, newValue) -> {
            if (!updatingShape && newValue != null) {
                setShape(shape.get().withInterpolation(newValue), null);
            }
        });
        frequency.addListener((obs, oldValue, newValue) -> {
            double clamped = Math.clamp(newValue.doubleValue(), MIN_FREQUENCY, MAX_FREQUENCY);
            if (clamped != newValue.doubleValue()) {
                frequency.set(clamped);  // re-enters this listener with a valid value
                return;
            }
            if (oscillator != null) oscillator.setFrequency(clamped);
        });
        volume.addListener((obs, oldValue, newValue) -> {
            double clamped = Math.clamp(newValue.doubleValue(), 0.0, 1.0);
            if (clamped != newValue.doubleValue()) {
                volume.set(clamped);
                return;
            }
            if (oscillator != null) oscillator.setGain(clamped);
        });
        outputDevice.selectedDeviceProperty().addListener((obs, oldDevice, newDevice) -> {
            if (isPlaying() && !Objects.equals(oldDevice, newDevice)) {
                stop();
                if (newDevice != null) play();
            }
        });
    }

    // ------------------------------------------------------------------
    // Properties
    // ------------------------------------------------------------------

    public ReadOnlyObjectProperty<WaveShape> shapeProperty() { return shape.getReadOnlyProperty(); }
    public WaveShape getShape() { return shape.get(); }

    public ObjectProperty<WavePreset> presetProperty() { return preset; }
    public WavePreset getPreset() { return preset.get(); }
    public void setPreset(WavePreset value) { preset.set(value); }

    public ObjectProperty<Interpolation> interpolationProperty() { return interpolation; }
    public Interpolation getInterpolation() { return interpolation.get(); }
    public void setInterpolation(Interpolation value) { interpolation.set(value); }

    public DoubleProperty frequencyProperty() { return frequency; }
    public double getFrequency() { return frequency.get(); }
    public void setFrequency(double hz) { frequency.set(hz); }

    public DoubleProperty volumeProperty() { return volume; }
    public double getVolume() { return volume.get(); }
    public void setVolume(double value) { volume.set(value); }

    public ReadOnlyBooleanProperty playingProperty() { return playing.getReadOnlyProperty(); }
    public boolean isPlaying() { return playing.get(); }

    public ReadOnlyStringProperty errorMessageProperty() { return errorMessage.getReadOnlyProperty(); }
    public String getErrorMessage() { return errorMessage.get(); }

    public DeviceSelectorViewModel outputDevice() { return outputDevice; }

    // ------------------------------------------------------------------
    // Commands: wave editing
    // ------------------------------------------------------------------

    /** Moves a point (see {@link WaveShape#withPointMoved}). */
    public void movePoint(int index, double x, double y) {
        WaveShape moved = shape.get().withPointMoved(index, x, y);
        if (!moved.equals(shape.get())) {
            setShape(moved, null);
        }
    }

    /**
     * Adds a point.
     *
     * @return index of the new point, or {@code -1} if there was no room for it
     */
    public int addPoint(double x, double y) {
        WaveShape current = shape.get();
        int index = current.insertionIndex(x);
        WaveShape added = current.withPointAdded(x, y);
        if (added == current) {
            return -1;
        }
        setShape(added, null);
        return index;
    }

    /**
     * Removes a point.
     *
     * @return {@code false} if the point cannot be removed (endpoints, or removing
     * it would put three points at the same x)
     */
    public boolean removePoint(int index) {
        WaveShape current = shape.get();
        if (!current.isRemovable(index)) {
            return false;
        }
        try {
            setShape(current.withPointRemoved(index), null);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Commands: playback
    // ------------------------------------------------------------------

    public void togglePlay() {
        if (isPlaying()) stop();
        else play();
    }

    public void play() {
        if (isPlaying()) return;
        errorMessage.set("");

        AudioDevice device = outputDevice.getSelectedDevice();
        if (device == null) {
            errorMessage.set("No output device selected.");
            return;
        }

        var osc = new Oscillator(AudioDevices.SAMPLE_RATE, Wavetable.of(shape.get()), frequency.get());
        osc.setGain(volume.get());
        try {
            stream = audioDevices.openOutput(device, osc,
                    error -> uiDispatcher.dispatch(() -> onPlaybackFailed(osc, error)));
        } catch (AudioDeviceException e) {
            errorMessage.set(e.getMessage());
            return;
        }
        oscillator = osc;
        playing.set(true);
    }

    /** Stops playback with a short fade-out; returns immediately. */
    public void stop() {
        if (!isPlaying()) return;

        oscillator.setGain(0.0);
        stream.close();
        oscillator = null;
        stream = null;
        playing.set(false);
    }

    @Override
    public void close() {
        stop();
        outputDevice.close();
    }

    // ------------------------------------------------------------------

    private void onPlaybackFailed(Oscillator failedOscillator, Exception error) {
        if (oscillator != failedOscillator) {
            return;  // an old stream that was already stopped
        }
        oscillator = null;
        stream = null;
        playing.set(false);
        errorMessage.set("Playback stopped: " + error.getMessage());
    }

    private void setShape(WaveShape newShape, WavePreset newPreset) {
        updatingShape = true;
        try {
            shape.set(newShape);
            preset.set(newPreset);
            interpolation.set(newShape.interpolation());
        } finally {
            updatingShape = false;
        }

        if (oscillator != null) {
            oscillator.setWavetable(Wavetable.of(newShape));
        }
    }
}
