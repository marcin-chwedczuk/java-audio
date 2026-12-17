package pl.marcinchwedczuk.javaaudio.gui.tools.hearing;

import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevice;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDeviceException;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioDevices;
import pl.marcinchwedczuk.javaaudio.domain.audio.AudioStream;
import pl.marcinchwedczuk.javaaudio.domain.audio.StreamFormat;
import pl.marcinchwedczuk.javaaudio.domain.hearing.AudiogramMode;
import pl.marcinchwedczuk.javaaudio.domain.hearing.AudiometryProcedure;
import pl.marcinchwedczuk.javaaudio.domain.hearing.AudiometryRunner;
import pl.marcinchwedczuk.javaaudio.domain.hearing.Ear;
import pl.marcinchwedczuk.javaaudio.domain.hearing.FrequencyRangeTest;
import pl.marcinchwedczuk.javaaudio.domain.hearing.HearingThreshold;
import pl.marcinchwedczuk.javaaudio.domain.hearing.TestToneSource;
import pl.marcinchwedczuk.javaaudio.gui.components.DeviceSelectorViewModel;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiDispatcher;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.UiTicker;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.ViewModel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.LongSupplier;
import java.util.random.RandomGenerator;

/**
 * ViewModel of the Hearing Tester: pure-tone audiogram (quick / full)
 * and a frequency-range test, with results in dBFS.
 */
public class HearingTesterViewModel implements ViewModel {
    public enum TestType {
        QUICK_AUDIOGRAM("Quick audiogram (~4 min)", AudiogramMode.QUICK),
        FULL_AUDIOGRAM("Full audiogram (~12 min)", AudiogramMode.FULL),
        FREQUENCY_RANGE("Frequency range (~2 min)", null);

        private final String displayName;
        private final AudiogramMode audiogramMode;

        TestType(String displayName, AudiogramMode audiogramMode) {
            this.displayName = displayName;
            this.audiogramMode = audiogramMode;
        }

        public String displayName() { return displayName; }

        public boolean isAudiogram() { return audiogramMode != null; }
    }

    public enum Stage { SETUP, RUNNING, RESULTS }

    /** Stereo formats to try, best first: 96 kHz for tones up to 22 kHz, 24 bit for very quiet tones. */
    static final List<StreamFormat> FORMATS = List.of(
            new StreamFormat(96_000f, 2, 24),
            new StreamFormat(48_000f, 2, 24),
            new StreamFormat(96_000f, 2, 16),
            new StreamFormat(48_000f, 2, 16));

    /** Reference tone for setting the system volume: same level as the first test tones. */
    public static final double REFERENCE_FREQUENCY = 1000;
    public static final int REFERENCE_LEVEL_DBFS = AudiometryProcedure.START_LEVEL_DBFS;

    public static final int MIN_RANGE_LEVEL_DBFS = -60;

    private final AudioDevices audioDevices;
    private final UiDispatcher uiDispatcher;
    private final UiTicker uiTicker;
    private final LongSupplier clock;
    private final RandomGenerator random;
    private final DeviceSelectorViewModel outputDevice;

    private final ObjectProperty<TestType> testType = new SimpleObjectProperty<>(this, "testType", TestType.QUICK_AUDIOGRAM);
    private final IntegerProperty rangeLevel = new SimpleIntegerProperty(this, "rangeLevel", FrequencyRangeTest.DEFAULT_LEVEL_DBFS);

    private final ReadOnlyObjectWrapper<Stage> stage = new ReadOnlyObjectWrapper<>(this, "stage", Stage.SETUP);
    private final ReadOnlyBooleanWrapper referencePlaying = new ReadOnlyBooleanWrapper(this, "referencePlaying");
    private final ReadOnlyDoubleWrapper progress = new ReadOnlyDoubleWrapper(this, "progress");
    private final ReadOnlyStringWrapper instruction = new ReadOnlyStringWrapper(this, "instruction");
    private final ReadOnlyIntegerWrapper recordedPresses = new ReadOnlyIntegerWrapper(this, "recordedPresses");
    private final ReadOnlyStringWrapper respondButtonText = new ReadOnlyStringWrapper(this, "respondButtonText", "I hear it");
    private final ReadOnlyStringWrapper streamFormat = new ReadOnlyStringWrapper(this, "streamFormat", "");
    private final ReadOnlyStringWrapper errorMessage = new ReadOnlyStringWrapper(this, "errorMessage", "");
    private final ReadOnlyStringWrapper warnings = new ReadOnlyStringWrapper(this, "warnings", "");
    private final ObservableList<HearingThreshold> thresholds = FXCollections.observableArrayList();
    private final ObservableList<FrequencyRangeTest.Result> rangeResults = FXCollections.observableArrayList();
    private final ReadOnlyObjectWrapper<TestType> resultsType = new ReadOnlyObjectWrapper<>(this, "resultsType");

    // Non-null while the output stream is open (reference tone or test).
    private TestToneSource tones;
    private AudioStream stream;

    // Non-null while a test runs.
    private AudiometryRunner audiometry;
    private FrequencyRangeTest rangeTest;
    private Runnable stopTicker;

    public HearingTesterViewModel(AudioDevices audioDevices, UiDispatcher uiDispatcher,
                                  UiTicker uiTicker, LongSupplier clock, RandomGenerator random) {
        this.audioDevices = Objects.requireNonNull(audioDevices);
        this.uiDispatcher = Objects.requireNonNull(uiDispatcher);
        this.uiTicker = Objects.requireNonNull(uiTicker);
        this.clock = Objects.requireNonNull(clock);
        this.random = Objects.requireNonNull(random);
        this.outputDevice = new DeviceSelectorViewModel(audioDevices::outputDevices);

        testType.addListener((obs, o, n) -> updateSetupInstruction());
        rangeLevel.addListener((obs, o, n) -> {
            int clamped = Math.clamp(n.intValue(), MIN_RANGE_LEVEL_DBFS, FrequencyRangeTest.MAX_LEVEL_DBFS);
            if (clamped != n.intValue()) rangeLevel.set(clamped);
        });
        outputDevice.selectedDeviceProperty().addListener((obs, o, n) -> {
            if (Objects.equals(o, n)) return;
            if (stage.get() == Stage.RUNNING) {
                abort();
                errorMessage.set("The output device changed, the test was stopped.");
            }
            stopReference();
            closeStream();
        });

        updateSetupInstruction();
    }

    // ------------------------------------------------------------------
    // Properties
    // ------------------------------------------------------------------

    public ObjectProperty<TestType> testTypeProperty() { return testType; }
    public TestType getTestType() { return testType.get(); }
    public void setTestType(TestType value) { testType.set(value); }

    /** Level of the frequency-range sweep, dBFS. */
    public IntegerProperty rangeLevelProperty() { return rangeLevel; }
    public int getRangeLevel() { return rangeLevel.get(); }
    public void setRangeLevel(int value) { rangeLevel.set(value); }

    public ReadOnlyObjectProperty<Stage> stageProperty() { return stage.getReadOnlyProperty(); }
    public Stage getStage() { return stage.get(); }

    public ReadOnlyBooleanProperty referencePlayingProperty() { return referencePlaying.getReadOnlyProperty(); }
    public boolean isReferencePlaying() { return referencePlaying.get(); }

    public ReadOnlyDoubleProperty progressProperty() { return progress.getReadOnlyProperty(); }
    public double getProgress() { return progress.get(); }

    public ReadOnlyStringProperty instructionProperty() { return instruction.getReadOnlyProperty(); }
    public String getInstruction() { return instruction.get(); }

    /**
     * Number of presses recorded in the current test. Increases on every accepted
     * press, whether or not a tone was playing, so the View can confirm the press
     * without revealing anything about the tones.
     */
    public ReadOnlyIntegerProperty recordedPressesProperty() { return recordedPresses.getReadOnlyProperty(); }
    public int getRecordedPresses() { return recordedPresses.get(); }

    public ReadOnlyStringProperty respondButtonTextProperty() { return respondButtonText.getReadOnlyProperty(); }
    public String getRespondButtonText() { return respondButtonText.get(); }

    /** Format of the output stream, e.g. "96 kHz, 24-bit, stereo"; empty until opened. */
    public ReadOnlyStringProperty streamFormatProperty() { return streamFormat.getReadOnlyProperty(); }
    public String getStreamFormat() { return streamFormat.get(); }

    public ReadOnlyStringProperty errorMessageProperty() { return errorMessage.getReadOnlyProperty(); }
    public String getErrorMessage() { return errorMessage.get(); }

    /** Reliability notes about the last results; empty if none. */
    public ReadOnlyStringProperty warningsProperty() { return warnings.getReadOnlyProperty(); }
    public String getWarnings() { return warnings.get(); }

    /** Audiogram results, sorted by ear (right first) and frequency. */
    public ObservableList<HearingThreshold> thresholds() { return thresholds; }

    public ObservableList<FrequencyRangeTest.Result> rangeResults() { return rangeResults; }

    /** Type of the test that produced the current results. */
    public ReadOnlyObjectProperty<TestType> resultsTypeProperty() { return resultsType.getReadOnlyProperty(); }
    public TestType getResultsType() { return resultsType.get(); }

    public DeviceSelectorViewModel outputDevice() { return outputDevice; }

    // ------------------------------------------------------------------
    // Commands
    // ------------------------------------------------------------------

    /** Plays/stops the 1 kHz reference tone (both ears) used to set the system volume. */
    public void toggleReference() {
        if (stage.get() != Stage.SETUP) return;
        if (referencePlaying.get()) {
            stopReference();
        } else if (ensureStream()) {
            tones.playSteady(null, REFERENCE_FREQUENCY, REFERENCE_LEVEL_DBFS);
            referencePlaying.set(true);
        }
    }

    public void start() {
        if (stage.get() != Stage.SETUP) return;
        stopReference();
        errorMessage.set("");
        if (!ensureStream()) return;

        long now = clock.getAsLong();
        if (testType.get().isAudiogram()) {
            int minLevel = stream.format().bitsPerSample() >= 24
                    ? AudiometryProcedure.MIN_LEVEL_DBFS_24_BIT
                    : AudiometryProcedure.MIN_LEVEL_DBFS_16_BIT;
            var procedure = new AudiometryProcedure(testType.get().audiogramMode, minLevel, random);
            audiometry = new AudiometryRunner(procedure, tones, random);
            audiometry.start(now);
        } else {
            double maxHz = FrequencyRangeTest.maxFrequencyFor(stream.format().sampleRate());
            rangeTest = new FrequencyRangeTest(tones, maxHz, rangeLevel.get());
            rangeTest.start(now);
        }

        recordedPresses.set(0);
        stage.set(Stage.RUNNING);
        updateRunningState();
        stopTicker = uiTicker.start(this::tick);
    }

    /** The listener pressed the button (or Space). */
    public void respond() {
        if (stage.get() != Stage.RUNNING) return;
        long now = clock.getAsLong();
        if (audiometry != null) audiometry.press(now);
        if (rangeTest != null) rangeTest.press(now);
        recordedPresses.set(recordedPresses.get() + 1);
        afterUpdate();
    }

    /** Stops a running test and goes back to setup. */
    public void abort() {
        if (stage.get() != Stage.RUNNING) return;
        stopTest();
        if (tones != null) tones.stop();
        stage.set(Stage.SETUP);
        updateSetupInstruction();
    }

    /** From results back to setup. */
    public void newTest() {
        if (stage.get() != Stage.RESULTS) return;
        stage.set(Stage.SETUP);
        updateSetupInstruction();
    }

    @Override
    public void close() {
        abort();
        stopReference();
        closeStream();
        outputDevice.close();
    }

    // ------------------------------------------------------------------

    private void tick() {
        if (stage.get() != Stage.RUNNING) return;
        long now = clock.getAsLong();
        if (audiometry != null) audiometry.tick(now);
        if (rangeTest != null) rangeTest.tick(now);
        afterUpdate();
    }

    private void afterUpdate() {
        boolean done = (audiometry != null && audiometry.isDone()) || (rangeTest != null && rangeTest.isDone());
        if (done) {
            finish();
        } else {
            updateRunningState();
        }
    }

    private void finish() {
        thresholds.clear();
        rangeResults.clear();
        var notes = new ArrayList<String>();

        if (audiometry != null) {
            AudiometryProcedure p = audiometry.procedure();
            thresholds.setAll(p.results().stream()
                    .sorted(Comparator.comparing(HearingThreshold::ear).reversed()
                            .thenComparingDouble(HearingThreshold::frequency))
                    .toList());

            if (p.falseAlarms() > 0) {
                notes.add(String.format("You pressed during %d of %d silent checks (no tone was played). "
                        + "Results may be too optimistic: press only when you are sure you hear a tone.",
                        p.falseAlarms(), p.catchTrials()));
            }
            if (audiometry.pressesOutsideTrials() > 3) {
                notes.add(String.format("You pressed %d times between tones.", audiometry.pressesOutsideTrials()));
            }
            for (Ear ear : p.unreliableRetests()) {
                notes.add(String.format("The 1 kHz re-test of the %s ear differs by more than %d dB "
                        + "from the first measurement: results may be unreliable.",
                        ear.displayName().toLowerCase(), AudiometryProcedure.RETEST_TOLERANCE_DB));
            }
            if (thresholds.stream().anyMatch(t -> t.kind() == HearingThreshold.Kind.BELOW_RANGE)) {
                notes.add("Some tones were heard even at the quietest level the app can play. "
                        + "Lower the system volume (and the reference tone with it) for exact values.");
            }
        } else {
            rangeResults.setAll(rangeTest.results());
            if (rangeTest.results().stream().anyMatch(FrequencyRangeTest.Result::heardUpToMax)) {
                notes.add(String.format("You heard the tone up to %.1f kHz, the highest frequency tested. "
                        + "The limit may be your headphones or sound card rather than your ears. "
                        + "For tones above 20 kHz, set the headphones' output to 96 kHz in Audio MIDI Setup.",
                        rangeTest.maxHz() / 1000));
            }
        }

        resultsType.set(testType.get());
        warnings.set(String.join("\n", notes));
        stopTest();
        closeStream();  // release the device while showing results
        stage.set(Stage.RESULTS);
        progress.set(1.0);
        instruction.set("Test finished.");
    }

    private void stopTest() {
        if (stopTicker != null) {
            stopTicker.run();
            stopTicker = null;
        }
        audiometry = null;
        rangeTest = null;
    }

    private void updateRunningState() {
        if (audiometry != null) {
            AudiometryProcedure p = audiometry.procedure();
            progress.set(p.progress());
            String ear = p.currentEar().map(e -> e.displayName().toLowerCase()).orElse("");
            instruction.set("Testing your " + ear + " ear. Press the button (or Space) whenever you hear a beep, even a very faint one.");
            respondButtonText.set("I hear it");
        } else if (rangeTest != null) {
            progress.set(rangeTest.progress());
            String ear = rangeTest.currentEar().displayName().toLowerCase();
            if (rangeTest.isSweeping()) {
                instruction.set("Testing your " + ear + " ear. " + rangeTest.currentPhase().instruction());
            } else {
                instruction.set("Get ready: testing your " + ear + " ear. " + rangeTest.currentPhase().instruction());
            }
            respondButtonText.set(rangeTest.currentPhase() == FrequencyRangeTest.Phase.ASCENDING
                    ? "It's gone" : "I hear it");
        }
    }

    private void updateSetupInstruction() {
        if (stage.get() != Stage.SETUP) return;
        String common = "Use wired headphones in a quiet room. Play the reference tone and set your "
                + "system volume so the tone is clearly audible but comfortable. "
                + "Do not change the volume during the test.\n\n";
        instruction.set(common + (testType.get().isAudiogram()
                ? "You will hear short beeping tones in one ear at a time, many of them very quiet. "
                  + "Press \"I hear it\" (or Space) whenever you hear one. Sometimes no tone is played, "
                  + "so do not guess."
                : "A steady tone rises in pitch: press as soon as it disappears. Then it falls from the "
                  + "top: press as soon as you hear it. Both ears are tested, the right one first."));
    }

    private boolean ensureStream() {
        if (stream != null) return true;
        AudioDevice device = outputDevice.getSelectedDevice();
        if (device == null) {
            errorMessage.set("No output device selected.");
            return false;
        }

        var newTones = new TestToneSource();
        try {
            stream = audioDevices.openOutput(device, FORMATS, newTones,
                    error -> uiDispatcher.dispatch(() -> onPlaybackFailed(newTones, error)));
        } catch (AudioDeviceException e) {
            errorMessage.set(e.getMessage());
            return false;
        }
        tones = newTones;
        streamFormat.set(stream.format().toString());
        errorMessage.set("");
        return true;
    }

    private void closeStream() {
        if (stream != null) {
            tones.stop();
            stream.close();
            stream = null;
            tones = null;
        }
    }

    private void stopReference() {
        if (referencePlaying.get()) {
            if (tones != null) tones.stop();
            referencePlaying.set(false);
        }
    }

    private void onPlaybackFailed(TestToneSource failedTones, Exception error) {
        if (tones != failedTones) return;  // an old stream
        stream = null;
        tones = null;
        referencePlaying.set(false);
        if (stage.get() == Stage.RUNNING) {
            stopTest();
            stage.set(Stage.SETUP);
            updateSetupInstruction();
        }
        errorMessage.set("Playback stopped: " + error.getMessage());
    }
}
