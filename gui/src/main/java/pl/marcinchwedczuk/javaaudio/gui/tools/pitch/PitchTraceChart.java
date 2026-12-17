package pl.marcinchwedczuk.javaaudio.gui.tools.pitch;

import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;
import pl.marcinchwedczuk.javaaudio.domain.pitch.VoiceRange;
import pl.marcinchwedczuk.javaaudio.gui.tools.pitch.VoicePitchViewModel.TracePoint;

import java.util.List;

import static pl.marcinchwedczuk.javaaudio.gui.tools.pitch.VoicePitchViewModel.TRACE_MAX_HZ;
import static pl.marcinchwedczuk.javaaudio.gui.tools.pitch.VoicePitchViewModel.TRACE_MIN_HZ;
import static pl.marcinchwedczuk.javaaudio.gui.tools.pitch.VoicePitchViewModel.TRACE_SECONDS;

/**
 * Pitch over the last seconds (newest on the right) on a log frequency scale,
 * over colored bands of the voice ranges. Gaps (unvoiced) break the line.
 */
public class PitchTraceChart extends Region {
    private static final double LEFT = 44, RIGHT = 10, TOP = 8, BOTTOM = 22;
    private static final double[] GRID_HZ = {50, 75, 100, 145, 175, 200, 300, 400};
    /** Points further apart than this are not connected. */
    private static final double MAX_JOIN_SECONDS = 0.035;

    private final Canvas canvas = new Canvas();
    private List<TracePoint> points = List.of();
    private double now = 0;

    public PitchTraceChart() {
        getStyleClass().add("pitch-trace");
        getChildren().add(canvas);
    }

    public void setTrace(List<TracePoint> points, double now) {
        this.points = points;
        this.now = now;
        draw();
    }

    @Override protected double computePrefWidth(double h) { return 700; }
    @Override protected double computePrefHeight(double w) { return 200; }
    @Override protected double computeMinHeight(double w) { return 120; }

    @Override
    protected void layoutChildren() {
        canvas.setWidth(getWidth());
        canvas.setHeight(getHeight());
        draw();
    }

    private void draw() {
        double w = canvas.getWidth(), h = canvas.getHeight();
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, w, h);
        double pw = w - LEFT - RIGHT, ph = h - TOP - BOTTOM;
        if (pw < 10 || ph < 10) return;

        // Range bands
        for (VoiceRange range : VoiceRange.values()) {
            double yTop = y(Math.min(range.toHz(), TRACE_MAX_HZ), ph);
            double yBottom = y(Math.max(range.fromHz(), TRACE_MIN_HZ), ph);
            g.setFill(RangeColors.tint(range));
            g.fillRect(LEFT, yTop, pw, yBottom - yTop);
        }

        // Grid and labels
        g.setFont(Font.font(11));
        g.setLineWidth(1);
        g.setTextAlign(TextAlignment.RIGHT);
        g.setTextBaseline(VPos.CENTER);
        for (double hz : GRID_HZ) {
            double y = Math.round(y(hz, ph)) + 0.5;
            g.setStroke(Color.rgb(0, 0, 0, 0.10));
            g.strokeLine(LEFT, y, LEFT + pw, y);
            g.setFill(Color.web("#444"));
            g.fillText(String.valueOf((int) hz), LEFT - 5, y);
        }
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.TOP);
        for (int s = 0; s <= TRACE_SECONDS; s += 2) {
            double x = Math.round(LEFT + pw - s / TRACE_SECONDS * pw) + 0.5;
            g.setStroke(Color.rgb(0, 0, 0, 0.10));
            g.strokeLine(x, TOP, x, TOP + ph);
            g.setFill(Color.web("#444"));
            g.fillText(s == 0 ? "now" : "-" + s + " s", Math.min(x, LEFT + pw - 10), TOP + ph + 5);
        }
        g.setStroke(Color.web("#999"));
        g.strokeRect(LEFT + 0.5, TOP + 0.5, pw - 1, ph - 1);

        // Pitch line
        g.setStroke(Color.web("#1f1f1f"));
        g.setLineWidth(2.2);
        g.setLineCap(StrokeLineCap.ROUND);
        g.setLineJoin(StrokeLineJoin.ROUND);
        TracePoint prev = null;
        g.beginPath();
        for (TracePoint p : points) {
            if (Double.isNaN(p.hz())) {
                prev = null;
                continue;
            }
            double x = LEFT + pw - (now - p.timeSeconds()) / TRACE_SECONDS * pw;
            double y = y(Math.clamp(p.hz(), TRACE_MIN_HZ, TRACE_MAX_HZ), ph);
            if (prev != null && p.timeSeconds() - prev.timeSeconds() <= MAX_JOIN_SECONDS) {
                g.lineTo(x, y);
            } else {
                g.moveTo(x, y);
                g.lineTo(x + 0.01, y);  // so isolated points are visible
            }
            prev = p;
        }
        g.stroke();
    }

    private static double y(double hz, double ph) {
        double p = Math.log(hz / TRACE_MIN_HZ) / Math.log(TRACE_MAX_HZ / TRACE_MIN_HZ);
        return TOP + ph * (1 - p);
    }
}
