package pl.marcinchwedczuk.javaaudio.gui.tools.spectrum;

import javafx.beans.Observable;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;
import pl.marcinchwedczuk.javaaudio.domain.spectrum.ColorMap;
import pl.marcinchwedczuk.javaaudio.domain.spectrum.FrequencyAxis;
import pl.marcinchwedczuk.javaaudio.domain.spectrum.SpectrumFrame;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Scrolling spectrogram: time left to right (newest on the right), frequency
 * bottom to top, level as color. One image column per spectrum frame.
 * <p>
 * Pixels live in a circular buffer of columns; the image is updated with two
 * {@code setPixels} calls (older part, newer part), so scrolling costs nothing.
 * Levels are kept per pixel too, so changing colors or the dB range is a cheap
 * recolor; changing the frequency axis or size re-resamples the history.
 */
public class Spectrogram extends Region {
    private static final double LEFT = 64;
    private static final double RIGHT = 82;
    private static final double TOP = 22;
    private static final double BOTTOM = 26;
    private static final Color TEXT = Color.web("#333333");
    private static final Color GRID = Color.rgb(255, 255, 255, 0.18);

    private final ImageView imageView = new ImageView();
    private final Canvas overlay = new Canvas();
    private final Label readout = new Label();

    private SpectrumAnalyzerViewModel viewModel;
    private long drawnFrames = 0;

    // Image state; width/height in device pixels.
    private int width = 0;
    private int height = 0;
    private double pixelScale = 1;
    private WritableImage image;
    private int[] pixels = new int[0];     // row-major, row 0 = top
    private float[] levels = new float[0]; // column-major, row 0 = bottom; NaN = no data
    private int head = 0;                  // next column to write
    private FrequencyAxis axis;

    public Spectrogram() {
        getStyleClass().add("spectrogram");
        imageView.setSmooth(false);
        overlay.setMouseTransparent(true);
        readout.getStyleClass().add("readout");
        readout.setVisible(false);
        readout.setMouseTransparent(true);
        getChildren().addAll(imageView, overlay, readout);

        setOnMouseMoved(this::updateReadout);
        setOnMouseDragged(this::updateReadout);
        setOnMouseExited(e -> readout.setVisible(false));
    }

    public void bind(SpectrumAnalyzerViewModel viewModel) {
        this.viewModel = viewModel;
        viewModel.framesAddedProperty().addListener((obs, o, n) -> drawNewFrames());
        for (Observable o : List.of(viewModel.historyResetsProperty(), viewModel.scaleProperty(),
                viewModel.maxFrequencyHzProperty())) {
            o.addListener(x -> rebuild());
        }
        for (Observable o : List.of(viewModel.colorMapProperty(), viewModel.floorDbProperty(),
                viewModel.ceilingDbProperty())) {
            o.addListener(x -> {
                recolor();
                drawOverlay();
            });
        }
        viewModel.speedProperty().addListener(x -> drawOverlay());
        rebuild();
    }

    @Override
    protected double computePrefWidth(double h) { return 800; }

    @Override
    protected double computePrefHeight(double w) { return 420; }

    @Override
    protected double computeMinWidth(double h) { return LEFT + RIGHT + 100; }

    @Override
    protected double computeMinHeight(double w) { return TOP + BOTTOM + 80; }

    @Override
    protected void layoutChildren() {
        double plotW = Math.max(1, Math.floor(getWidth() - LEFT - RIGHT));
        double plotH = Math.max(1, Math.floor(getHeight() - TOP - BOTTOM));
        double scale = getScene() != null && getScene().getWindow() != null
                ? getScene().getWindow().getOutputScaleX() : 1;

        imageView.relocate(LEFT, TOP);
        imageView.setFitWidth(plotW);
        imageView.setFitHeight(plotH);
        overlay.setWidth(getWidth());
        overlay.setHeight(getHeight());
        overlay.relocate(0, 0);
        readout.autosize();
        readout.relocate(LEFT + 6, TOP + 6);

        int w = (int) Math.round(plotW * scale);
        int h = (int) Math.round(plotH * scale);
        if (w != width || h != height || scale != pixelScale) {
            width = w;
            height = h;
            pixelScale = scale;
            pixels = new int[w * h];
            levels = new float[w * h];
            image = new WritableImage(w, h);
            imageView.setImage(image);
            rebuild();
        } else {
            drawOverlay();
        }
    }

    // --- Drawing the spectrogram ---

    /** Redraws all columns from the history (new size, axis or history). */
    private void rebuild() {
        if (viewModel == null || width == 0) return;
        axis = viewModel.frequencyAxis();
        Arrays.fill(levels, Float.NaN);
        head = 0;

        var history = viewModel.history();
        int n = Math.min(width, history.size());
        var newestFirst = new ArrayList<SpectrumFrame>(n);
        for (SpectrumFrame f : history.newestFirst()) {
            if (newestFirst.size() == n) break;
            newestFirst.add(f);
        }
        // Empty columns on the left, history on the right.
        // (with n == width or n == 0 this wraps to 0; afterwards head is the oldest column again)
        head = (width - n) % width;
        for (int i = n - 1; i >= 0; i--) writeColumn(newestFirst.get(i));
        drawnFrames = viewModel.getFramesAdded();

        recolor();
        drawOverlay();
    }

    private void drawNewFrames() {
        if (width == 0 || axis == null) return;
        long total = viewModel.getFramesAdded();
        int count = (int) Math.min(total - drawnFrames, Integer.MAX_VALUE);
        drawnFrames = total;
        if (count <= 0) return;
        if (count >= width || count > viewModel.history().size()) {
            rebuild();
            return;
        }

        var history = viewModel.history();
        var colorMap = viewModel.getColorMap();
        for (int i = count - 1; i >= 0; i--) {
            int col = head;
            writeColumn(history.fromNewest(i));
            colorColumn(col, colorMap);
        }
        pushImage();
    }

    private void writeColumn(SpectrumFrame frame) {
        double[] rows = axis.resample(frame, height);
        int base = head * height;
        for (int r = 0; r < height; r++) levels[base + r] = (float) rows[r];
        head = (head + 1) % width;
    }

    private void recolor() {
        if (width == 0) return;
        var colorMap = viewModel.getColorMap();
        for (int c = 0; c < width; c++) colorColumn(c, colorMap);
        pushImage();
    }

    private void colorColumn(int col, ColorMap colorMap) {
        int base = col * height;
        for (int r = 0; r < height; r++) {
            float level = levels[base + r];
            int argb = Float.isNaN(level) ? 0xff000000 : colorMap.argb(viewModel.normalize(level));
            pixels[(height - 1 - r) * width + col] = argb;
        }
    }

    /** Copies the circular buffer to the image: oldest column at x = 0. */
    private void pushImage() {
        var writer = image.getPixelWriter();
        var format = PixelFormat.getIntArgbInstance();
        writer.setPixels(0, 0, width - head, height, format, pixels, head, width);
        if (head > 0) writer.setPixels(width - head, 0, head, height, format, pixels, 0, width);
    }

    // --- Axes, grid and color bar ---

    private void drawOverlay() {
        if (viewModel == null || axis == null) return;
        GraphicsContext g = overlay.getGraphicsContext2D();
        g.clearRect(0, 0, overlay.getWidth(), overlay.getHeight());
        double plotW = width / pixelScale;
        double plotH = height / pixelScale;
        double bottom = TOP + plotH;
        double right = LEFT + plotW;
        g.setFont(Font.font(11));
        g.setLineWidth(1);

        // Frequency axis (left)
        g.setTextAlign(TextAlignment.RIGHT);
        g.setTextBaseline(VPos.CENTER);
        double lastLabelY = Double.POSITIVE_INFINITY;
        for (double hz : axis.ticks()) {
            double y = Math.round(bottom - axis.toPosition(hz) * plotH) + 0.5;
            if (y < TOP - 0.5 || y > bottom + 0.5) continue;
            g.setStroke(GRID);
            g.strokeLine(LEFT, y, right, y);
            g.setStroke(TEXT);
            g.strokeLine(LEFT - 4, y, LEFT, y);
            if (lastLabelY - y >= 13) {
                g.setFill(TEXT);
                g.fillText(shortHz(hz), LEFT - 7, y);
                lastLabelY = y;
            }
        }
        g.save();
        g.translate(13, TOP + plotH / 2);
        g.rotate(-90);
        g.setTextAlign(TextAlignment.CENTER);
        g.fillText("Frequency (Hz)", 0, 0);
        g.restore();

        // Time axis (bottom): seconds before now.
        double secondsPerPoint = viewModel.secondsPerColumn() * pixelScale;
        double visibleSeconds = plotW * secondsPerPoint;
        double step = niceTimeStep(70 * secondsPerPoint);
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.TOP);
        for (double s = 0; s <= visibleSeconds + 1e-9; s += step) {
            double x = Math.round(right - s / secondsPerPoint) + 0.5;
            g.setStroke(GRID);
            if (s > 0) g.strokeLine(x, TOP, x, bottom);
            g.setStroke(TEXT);
            g.strokeLine(x, bottom, x, bottom + 4);
            g.fillText(s == 0 ? "now" : "-" + formatSeconds(s), Math.min(x, right - 8), bottom + 6);
        }

        // Frame around the plot
        g.setStroke(Color.web("#888888"));
        g.strokeRect(LEFT - 0.5, TOP - 0.5, plotW + 1, plotH + 1);

        // Color bar (right)
        var colorMap = viewModel.getColorMap();
        double barX = right + 12;
        double barW = 12;
        for (int y = 0; y < (int) plotH; y++) {
            int argb = colorMap.argb(1 - y / (plotH - 1));
            g.setFill(Color.rgb((argb >> 16) & 0xff, (argb >> 8) & 0xff, argb & 0xff));
            g.fillRect(barX, TOP + y, barW, 1);
        }
        g.setStroke(Color.web("#888888"));
        g.strokeRect(barX - 0.5, TOP - 0.5, barW + 1, plotH + 1);

        double floor = viewModel.getFloorDb();
        double ceiling = viewModel.getCeilingDb();
        double dbStep = (ceiling - floor) > 80 ? 20 : 10;
        g.setFill(TEXT);
        g.setTextAlign(TextAlignment.LEFT);
        g.setTextBaseline(VPos.CENTER);
        for (double db = Math.ceil(floor / dbStep) * dbStep; db <= ceiling + 1e-9; db += dbStep) {
            double y = Math.round(bottom - (db - floor) / (ceiling - floor) * plotH) + 0.5;
            g.setStroke(TEXT);
            g.strokeLine(barX + barW, y, barX + barW + 3, y);
            g.fillText(String.format(Locale.ROOT, "%.0f", db), barX + barW + 6, y);
        }
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.BOTTOM);
        g.fillText("dBFS", barX + barW / 2 + 8, TOP - 5);
    }

    // --- Mouse readout ---

    private void updateReadout(MouseEvent e) {
        double plotW = width / pixelScale;
        double plotH = height / pixelScale;
        double x = e.getX() - LEFT;
        double y = e.getY() - TOP;
        if (viewModel == null || x < 0 || y < 0 || x >= plotW || y >= plotH) {
            readout.setVisible(false);
            return;
        }
        int columnFromNewest = (int) ((plotW - 1 - x) * pixelScale);
        readout.setText(viewModel.readout(columnFromNewest, 1 - y / plotH));
        readout.setVisible(true);
        requestLayout();
    }

    // --- Formatting ---

    static String shortHz(double hz) {
        if (hz >= 1000) {
            double k = hz / 1000;
            return (k == Math.rint(k) ? String.valueOf((long) k) : String.format(Locale.ROOT, "%.1f", k)) + "k";
        }
        return String.valueOf((long) hz);
    }

    private static double niceTimeStep(double minSeconds) {
        for (double s : new double[]{0.25, 0.5, 1, 2, 5, 10, 15, 30, 60, 120}) {
            if (s >= minSeconds) return s;
        }
        return 300;
    }

    private static String formatSeconds(double s) {
        return (s == Math.rint(s) ? String.valueOf((long) s) : String.valueOf(s)) + " s";
    }
}
