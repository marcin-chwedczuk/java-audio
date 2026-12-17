package pl.marcinchwedczuk.javaaudio.gui.tools.hearing;

import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.beans.binding.Bindings;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Slider;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;
import pl.marcinchwedczuk.javaaudio.domain.hearing.AudiometryProcedure;
import pl.marcinchwedczuk.javaaudio.domain.hearing.Ear;
import pl.marcinchwedczuk.javaaudio.domain.hearing.FrequencyRangeTest;
import pl.marcinchwedczuk.javaaudio.domain.hearing.HearingThreshold;
import pl.marcinchwedczuk.javaaudio.gui.components.DeviceSelector;
import pl.marcinchwedczuk.javaaudio.gui.tools.hearing.HearingTesterViewModel.Stage;
import pl.marcinchwedczuk.javaaudio.gui.tools.hearing.HearingTesterViewModel.TestType;

import java.io.IOException;
import java.util.Objects;
import java.util.TreeSet;

/**
 * View (FXML code-behind) of the Hearing Tester.
 */
public class HearingTesterView {
    static Parent load(HearingTesterViewModel viewModel) {
        try {
            FXMLLoader loader = new FXMLLoader(HearingTesterView.class.getResource("HearingTesterView.fxml"));
            loader.setControllerFactory(type -> new HearingTesterView(viewModel));
            return loader.load();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** Chart Y axis shows -dBFS so that better hearing (quieter threshold) is higher up. */
    private static final double CHART_LOUDEST_DBFS = -10;
    private static final double CHART_QUIETEST_DBFS = -120;

    private final HearingTesterViewModel viewModel;

    @FXML private BorderPane root;
    @FXML private GridPane settings;
    @FXML private ComboBox<TestType> testTypeCombo;
    @FXML private DeviceSelector outputSelector;
    @FXML private Label rangeLevelTitle;
    @FXML private Slider rangeLevelSlider;
    @FXML private Label rangeLevelLabel;

    @FXML private VBox setupPane;
    @FXML private Label setupInstruction;
    @FXML private Button referenceButton;
    @FXML private Button startButton;
    @FXML private Label formatLabel;

    @FXML private VBox runningPane;
    @FXML private Label runningInstruction;
    @FXML private Button respondButton;
    @FXML private ProgressBar progressBar;
    @FXML private Button abortButton;

    @FXML private VBox resultsPane;
    @FXML private LineChart<Number, Number> audiogramChart;
    @FXML private NumberAxis frequencyAxis;
    @FXML private NumberAxis levelAxis;
    @FXML private GridPane resultsTable;
    @FXML private Label warningsLabel;
    @FXML private Button newTestButton;

    @FXML private Label errorLabel;

    private boolean spaceDown = false;

    public HearingTesterView(HearingTesterViewModel viewModel) {
        this.viewModel = Objects.requireNonNull(viewModel);
    }

    @FXML
    private void initialize() {
        // Settings (only editable in setup)
        testTypeCombo.getItems().setAll(TestType.values());
        testTypeCombo.setButtonCell(testTypeCell());
        testTypeCombo.setCellFactory(list -> testTypeCell());
        testTypeCombo.valueProperty().bindBidirectional(viewModel.testTypeProperty());
        outputSelector.bind(viewModel.outputDevice());
        settings.disableProperty().bind(viewModel.stageProperty().isNotEqualTo(Stage.SETUP));

        rangeLevelSlider.setMin(HearingTesterViewModel.MIN_RANGE_LEVEL_DBFS);
        rangeLevelSlider.setMax(FrequencyRangeTest.MAX_LEVEL_DBFS);
        rangeLevelSlider.setValue(viewModel.getRangeLevel());
        rangeLevelSlider.valueProperty().addListener((obs, o, n) -> viewModel.setRangeLevel((int) Math.round(n.doubleValue())));
        viewModel.rangeLevelProperty().addListener((obs, o, n) -> rangeLevelSlider.setValue(n.doubleValue()));
        rangeLevelLabel.textProperty().bind(viewModel.rangeLevelProperty().asString("%d dBFS"));
        var isRange = viewModel.testTypeProperty().isEqualTo(TestType.FREQUENCY_RANGE);
        for (var node : new javafx.scene.Node[]{rangeLevelTitle, rangeLevelSlider, rangeLevelLabel}) {
            node.visibleProperty().bind(isRange);
            node.managedProperty().bind(isRange);
        }

        // Stage panes
        showFor(setupPane, Stage.SETUP);
        showFor(runningPane, Stage.RUNNING);
        showFor(resultsPane, Stage.RESULTS);

        // Setup
        setupInstruction.textProperty().bind(viewModel.instructionProperty());
        referenceButton.textProperty().bind(Bindings.when(viewModel.referencePlayingProperty())
                .then("Stop reference tone").otherwise("Play reference tone"));
        referenceButton.setOnAction(e -> viewModel.toggleReference());
        startButton.setOnAction(e -> viewModel.start());
        formatLabel.textProperty().bind(Bindings.createStringBinding(
                () -> viewModel.getStreamFormat().isEmpty() ? "" : "Output format: " + viewModel.getStreamFormat(),
                viewModel.streamFormatProperty()));

        // Running
        runningInstruction.textProperty().bind(viewModel.instructionProperty());
        respondButton.textProperty().bind(viewModel.respondButtonTextProperty());
        // React on press (not release): reaction time matters.
        respondButton.setOnMousePressed(e -> viewModel.respond());
        // Confirm every recorded press (mouse or Space) with a short flash.
        viewModel.recordedPressesProperty().addListener((obs, o, n) -> {
            if (n.intValue() > o.intValue()) flashRespondButton();
        });
        progressBar.progressProperty().bind(viewModel.progressProperty());
        abortButton.setOnAction(e -> viewModel.abort());

        root.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene != null) installSpaceKey(scene);
        });

        // Results
        setUpChart();
        viewModel.stageProperty().addListener((obs, o, n) -> {
            if (n == Stage.RESULTS) showResults();
        });
        warningsLabel.textProperty().bind(viewModel.warningsProperty());
        newTestButton.setOnAction(e -> viewModel.newTest());

        errorLabel.textProperty().bind(viewModel.errorMessageProperty());
    }

    private static final PseudoClass FLASH = PseudoClass.getPseudoClass("flash");
    private static final Duration FLASH_DURATION = Duration.millis(200);
    private PauseTransition flashEnd;

    /** Briefly highlights and "presses in" the button. Looks the same whether a tone played or not. */
    private void flashRespondButton() {
        respondButton.pseudoClassStateChanged(FLASH, true);

        var press = new ScaleTransition(Duration.millis(80), respondButton);
        press.setToX(0.95);
        press.setToY(0.95);
        press.setAutoReverse(true);
        press.setCycleCount(2);
        press.playFromStart();

        if (flashEnd != null) flashEnd.stop();
        flashEnd = new PauseTransition(FLASH_DURATION);
        flashEnd.setOnFinished(e -> respondButton.pseudoClassStateChanged(FLASH, false));
        flashEnd.play();
    }

    private void showFor(VBox pane, Stage stage) {
        var visible = viewModel.stageProperty().isEqualTo(stage);
        pane.visibleProperty().bind(visible);
        pane.managedProperty().bind(visible);
    }

    private void installSpaceKey(Scene scene) {
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() != KeyCode.SPACE || viewModel.getStage() != Stage.RUNNING) return;
            // Ignore auto-repeat while the key is held.
            if (!spaceDown) viewModel.respond();
            spaceDown = true;
            e.consume();
        });
        scene.addEventFilter(KeyEvent.KEY_RELEASED, e -> {
            if (e.getCode() == KeyCode.SPACE) spaceDown = false;
        });
    }

    // ------------------------------------------------------------------
    // Results
    // ------------------------------------------------------------------

    private void setUpChart() {
        // X: log2(frequency / 1 kHz), one tick per octave.
        frequencyAxis.setLowerBound(log2(200));
        frequencyAxis.setUpperBound(log2(18_000));
        frequencyAxis.setTickUnit(1);
        frequencyAxis.setMinorTickVisible(false);
        frequencyAxis.setTickLabelFormatter(new StringConverter<>() {
            @Override public String toString(Number x) {
                // Label only whole octaves (not the axis bounds).
                double v = x.doubleValue();
                return Math.abs(v - Math.rint(v)) < 1e-6 ? formatHz(1000 * Math.pow(2, v)) : "";
            }
            @Override public Number fromString(String s) { throw new UnsupportedOperationException(); }
        });

        audiogramChart.setVerticalZeroLineVisible(false);
        audiogramChart.setHorizontalZeroLineVisible(false);

        // Y: -dBFS, so quieter thresholds (better hearing) are higher.
        levelAxis.setLowerBound(-CHART_LOUDEST_DBFS);
        levelAxis.setUpperBound(-CHART_QUIETEST_DBFS);
        levelAxis.setTickUnit(10);
        levelAxis.setTickLabelFormatter(new StringConverter<>() {
            @Override public String toString(Number y) { return String.format("%.0f", -y.doubleValue()); }
            @Override public Number fromString(String s) { throw new UnsupportedOperationException(); }
        });
    }

    private void showResults() {
        boolean audiogram = viewModel.getResultsType() != null && viewModel.getResultsType().isAudiogram();
        audiogramChart.setVisible(audiogram);
        audiogramChart.setManaged(audiogram);
        resultsTable.getChildren().clear();

        if (audiogram) {
            showAudiogram();
        } else {
            showRange();
        }
    }

    private void showAudiogram() {
        var right = new XYChart.Series<Number, Number>();
        right.setName("Right ear (O)");
        var left = new XYChart.Series<Number, Number>();
        left.setName("Left ear (X)");

        for (HearingThreshold t : viewModel.thresholds()) {
            if (!t.isHeard()) continue;  // listed in the table
            var point = new XYChart.Data<Number, Number>(log2(t.frequency()), -t.levelDbfs());
            (t.ear() == Ear.RIGHT ? right : left).getData().add(point);
        }
        audiogramChart.getData().setAll(java.util.List.of(right, left));

        // Table like on a clinical audiogram: frequencies as columns, one row per ear.
        var frequencies = new TreeSet<Double>();
        viewModel.thresholds().forEach(t -> frequencies.add(t.frequency()));
        addCell(header("Hz"), 0, 0);
        addCell(header("Right (dBFS)"), 0, 1);
        addCell(header("Left (dBFS)"), 0, 2);
        int col = 1;
        for (double f : frequencies) {
            addCell(header(formatHz(f)), col, 0);
            addCell(new Label(cell(Ear.RIGHT, f)), col, 1);
            addCell(new Label(cell(Ear.LEFT, f)), col, 2);
            col++;
        }
        boolean anyNotHeard = viewModel.thresholds().stream().anyMatch(t -> !t.isHeard());
        if (anyNotHeard) {
            var note = new Label("- not heard even at " + AudiometryProcedure.MAX_LEVEL_DBFS
                    + " dBFS (the loudest test tone)");
            note.getStyleClass().add("note");
            resultsTable.add(note, 0, 3, col, 1);
        }
    }

    private void addCell(Label label, int col, int row) {
        resultsTable.add(label, col, row);
    }

    private static Label header(String text) {
        var label = new Label(text);
        label.getStyleClass().add("header");
        return label;
    }

    private void showRange() {
        addRow(0, "Ear", "Highest audible frequency", "Rising / falling sweep", true);
        int row = 1;
        for (FrequencyRangeTest.Result r : viewModel.rangeResults()) {
            String estimate = r.heardUpToMax()
                    ? "≥ " + kHz(r.ascendingHz())
                    : kHz(r.estimateHz());
            addRow(row++, r.ear().displayName(), estimate,
                    kHz(r.ascendingHz()) + " / " + kHz(r.descendingHz()), false);
        }
    }

    private String cell(Ear ear, double frequency) {
        return viewModel.thresholds().stream()
                .filter(t -> t.ear() == ear && t.frequency() == frequency)
                .findFirst()
                .map(t -> switch (t.kind()) {
                    case THRESHOLD -> String.valueOf(t.levelDbfs());
                    case NO_RESPONSE -> "-";
                    case BELOW_RANGE -> "≤" + t.levelDbfs();
                })
                .orElse("-");
    }

    private void addRow(int row, String a, String b, String c, boolean header) {
        Label[] labels = {new Label(a), new Label(b), new Label(c)};
        for (int col = 0; col < labels.length; col++) {
            if (header) labels[col].getStyleClass().add("header");
            resultsTable.add(labels[col], col, row);
        }
    }

    private static double log2(double hz) {
        return Math.log(hz / 1000) / Math.log(2);
    }

    private static String formatHz(double hz) {
        double rounded = Math.round(hz / 10) * 10;
        return rounded >= 1000
                ? (rounded % 1000 == 0 ? String.format("%.0fk", rounded / 1000) : String.format("%.1fk", rounded / 1000))
                : String.format("%.0f", rounded);
    }

    private static String kHz(double hz) {
        return String.format("%.1f kHz", hz / 1000);
    }

    private static ListCell<TestType> testTypeCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(TestType item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.displayName());
            }
        };
    }
}
