package pl.marcinchwedczuk.javaaudio.gui.tools.scope;

import javafx.beans.Observable;
import javafx.geometry.VPos;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;
import pl.marcinchwedczuk.javaaudio.domain.scope.ScopeFrame;
import pl.marcinchwedczuk.javaaudio.gui.tools.scope.OscilloscopeViewModel.Status;

import java.util.List;

import static pl.marcinchwedczuk.javaaudio.gui.tools.scope.OscilloscopeViewModel.HORIZONTAL_DIVISIONS;
import static pl.marcinchwedczuk.javaaudio.gui.tools.scope.OscilloscopeViewModel.VERTICAL_DIVISIONS;

/**
 * The scope's screen: grid, traces, trigger markers, status and a mouse readout.
 * Dragging on the screen sets the trigger level.
 */
public class ScopeScreen extends Region {
    static final Color[] CHANNEL_COLORS = {Color.web("#f2c94c"), Color.web("#56ccf2")};
    private static final Color BACKGROUND = Color.web("#0d1117");
    private static final Color GRID = Color.rgb(255, 255, 255, 0.11);
    private static final Color AXIS = Color.rgb(255, 255, 255, 0.28);
    private static final Color TRIGGER_POSITION = Color.web("#ff9f43");
    private static final Font FONT = Font.font("Monospaced", 12);

    private final Canvas canvas = new Canvas();
    private OscilloscopeViewModel viewModel;
    private String readout = null;
    private boolean draggingLevel = false;

    public ScopeScreen() {
        getStyleClass().add("scope-screen");
        getChildren().add(canvas);
        setCursor(Cursor.CROSSHAIR);

        setOnMouseMoved(this::updateReadout);
        setOnMouseExited(e -> {
            readout = null;
            draw();
        });
        setOnMousePressed(e -> {
            draggingLevel = true;
            setLevel(e);
        });
        setOnMouseDragged(e -> {
            setLevel(e);
            updateReadout(e);
        });
        setOnMouseReleased(e -> {
            draggingLevel = false;
            draw();
        });
    }

    public void bind(OscilloscopeViewModel viewModel) {
        this.viewModel = viewModel;
        for (Observable o : List.of(viewModel.frameProperty(), viewModel.timePerDivProperty(),
                viewModel.fsPerDivProperty(), viewModel.triggerLevelProperty(), viewModel.triggerChannelProperty(),
                viewModel.channel1VisibleProperty(), viewModel.channel2VisibleProperty(),
                viewModel.statusProperty(), viewModel.channelCountProperty())) {
            o.addListener(x -> draw());
        }
        draw();
    }

    @Override protected double computePrefWidth(double h) { return 700; }
    @Override protected double computePrefHeight(double w) { return 440; }
    @Override protected double computeMinWidth(double h) { return 300; }
    @Override protected double computeMinHeight(double w) { return 200; }

    @Override
    protected void layoutChildren() {
        canvas.setWidth(getWidth());
        canvas.setHeight(getHeight());
        draw();
    }

    // --- Drawing ---

    private void draw() {
        double w = canvas.getWidth(), h = canvas.getHeight();
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.setFill(BACKGROUND);
        g.fillRect(0, 0, w, h);
        if (viewModel == null || w < 20 || h < 20) return;

        drawGrid(g, w, h);

        ScopeFrame frame = viewModel.getFrame();
        if (frame != null) {
            g.save();
            g.beginPath();
            g.rect(0, 0, w, h);
            g.clip();
            for (int c = frame.channels() - 1; c >= 0; c--) {
                if (viewModel.isChannelVisible(c)) drawTrace(g, frame, c, w, h);
            }
            g.restore();
        }

        drawMarkers(g, w, h);
        drawLabels(g, w, h);
    }

    private void drawGrid(GraphicsContext g, double w, double h) {
        g.setLineWidth(1);
        g.setStroke(GRID);
        for (int i = 1; i < HORIZONTAL_DIVISIONS; i++) {
            double x = Math.round(i * w / HORIZONTAL_DIVISIONS) + 0.5;
            g.strokeLine(x, 0, x, h);
        }
        for (int i = 1; i < VERTICAL_DIVISIONS; i++) {
            double y = Math.round(i * h / VERTICAL_DIVISIONS) + 0.5;
            g.strokeLine(0, y, w, y);
        }
        // Center axes with minor ticks (5 per division)
        g.setStroke(AXIS);
        double cx = Math.round(w / 2) + 0.5, cy = Math.round(h / 2) + 0.5;
        g.strokeLine(cx, 0, cx, h);
        g.strokeLine(0, cy, w, cy);
        for (int i = 0; i <= HORIZONTAL_DIVISIONS * 5; i++) {
            double x = Math.round(i * w / (HORIZONTAL_DIVISIONS * 5)) + 0.5;
            g.strokeLine(x, cy - 3, x, cy + 3);
        }
        for (int i = 0; i <= VERTICAL_DIVISIONS * 5; i++) {
            double y = Math.round(i * h / (VERTICAL_DIVISIONS * 5)) + 0.5;
            g.strokeLine(cx - 3, y, cx + 3, y);
        }
    }

    private void drawTrace(GraphicsContext g, ScopeFrame frame, int channel, double w, double h) {
        float[] s = frame.samples()[channel];
        double window = viewModel.windowSeconds();
        double t0 = -window / 2;
        double pxPerSecond = w / window;
        double pxPerSample = pxPerSecond / frame.sampleRate();
        double yScale = (h / 2) / viewModel.screenAmplitude();
        double cy = h / 2;

        g.setStroke(CHANNEL_COLORS[channel]);
        g.setFill(CHANNEL_COLORS[channel]);
        g.setLineWidth(1.5);

        if (pxPerSample < 0.5) {
            // Many samples per pixel: draw the min..max envelope of each pixel column.
            int columns = (int) Math.ceil(w);
            for (int px = 0; px < columns; px++) {
                double ta = t0 + px / pxPerSecond, tb = t0 + (px + 1) / pxPerSecond;
                int ka = (int) Math.floor((ta - frame.firstSampleTime()) * frame.sampleRate()) - 1;
                int kb = (int) Math.ceil((tb - frame.firstSampleTime()) * frame.sampleRate());
                ka = Math.max(ka, 0);
                kb = Math.min(kb, s.length - 1);
                if (ka > kb) continue;
                float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
                for (int k = ka; k <= kb; k++) {
                    min = Math.min(min, s[k]);
                    max = Math.max(max, s[k]);
                }
                g.strokeLine(px + 0.5, cy - max * yScale, px + 0.5, cy - min * yScale);
            }
            return;
        }

        int n = s.length;
        double[] xs = new double[n], ys = new double[n];
        for (int k = 0; k < n; k++) {
            xs[k] = (frame.timeOf(k) - t0) * pxPerSecond;
            ys[k] = cy - s[k] * yScale;
        }
        g.strokePolyline(xs, ys, n);
        if (pxPerSample >= 6) {
            // Zoomed in: show the actual samples.
            for (int k = 0; k < n; k++) {
                if (xs[k] >= -3 && xs[k] <= w + 3) g.fillOval(xs[k] - 2, ys[k] - 2, 4, 4);
            }
        }
    }

    private void drawMarkers(GraphicsContext g, double w, double h) {
        // Trigger position (middle, top)
        double cx = w / 2;
        g.setFill(TRIGGER_POSITION);
        g.fillPolygon(new double[]{cx - 6, cx + 6, cx}, new double[]{0, 0, 8}, 3);

        // Trigger level (right edge), in the trigger channel's color
        int tc = Math.min(viewModel.getTriggerChannel(), CHANNEL_COLORS.length - 1);
        double y = h / 2 - viewModel.getTriggerLevel() / viewModel.screenAmplitude() * (h / 2);
        boolean offScreen = y < 0 || y > h;
        y = Math.clamp(y, 6, h - 6);
        g.setFill(CHANNEL_COLORS[tc]);
        g.fillPolygon(new double[]{w, w, w - 10}, new double[]{y - 6, y + 6, y}, 3);
        if (offScreen) {
            g.setFont(FONT);
            g.setTextAlign(TextAlignment.RIGHT);
            g.setTextBaseline(VPos.CENTER);
            g.fillText(y < h / 2 ? "T↑" : "T↓", w - 13, y);
        }
        if (draggingLevel) {
            g.setStroke(CHANNEL_COLORS[tc]);
            g.setLineWidth(1);
            g.setLineDashes(6, 4);
            g.strokeLine(0, y, w, y);
            g.setLineDashes((double[]) null);
        }
    }

    private void drawLabels(GraphicsContext g, double w, double h) {
        g.setFont(FONT);
        g.setTextBaseline(VPos.TOP);
        g.setTextAlign(TextAlignment.LEFT);
        g.setFill(Color.rgb(230, 230, 230));
        g.fillText(OscilloscopeViewModel.formatDivision(viewModel.getTimePerDiv()) + "/div   "
                + OscilloscopeViewModel.formatFsDivision(viewModel.getFsPerDiv()) + "/div", 8, 6);

        Status status = viewModel.getStatus();
        g.setTextAlign(TextAlignment.RIGHT);
        g.setFill(switch (status) {
            case TRIGGERED -> Color.web("#6fcf97");
            case AUTO -> Color.web("#f2c94c");
            case WAITING, SINGLE_WAITING -> Color.web("#ff9f43");
            case STOPPED, SINGLE_CAPTURED -> Color.web("#eb5757");
        });
        g.fillText(status.displayName(), w - 16, 6);

        if (readout != null) {
            g.setTextAlign(TextAlignment.LEFT);
            g.setTextBaseline(VPos.BOTTOM);
            g.setFill(Color.rgb(0, 0, 0, 0.6));
            g.fillRect(4, h - 24, readout.length() * 7.4 + 10, 20);
            g.setFill(Color.WHITE);
            g.fillText(readout, 9, h - 7);
        }
    }

    // --- Mouse ---

    private void updateReadout(MouseEvent e) {
        if (viewModel == null) return;
        readout = viewModel.readout(e.getX() / getWidth(), e.getY() / getHeight());
        draw();
    }

    private void setLevel(MouseEvent e) {
        if (viewModel == null) return;
        viewModel.setTriggerLevelFromScreen(e.getY() / getHeight());
    }
}
