package pl.marcinchwedczuk.javaaudio.gui.tools.pitch;

import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import pl.marcinchwedczuk.javaaudio.domain.pitch.VoiceRange;

import static pl.marcinchwedczuk.javaaudio.gui.tools.pitch.VoicePitchViewModel.GAUGE_MAX_HZ;
import static pl.marcinchwedczuk.javaaudio.gui.tools.pitch.VoicePitchViewModel.GAUGE_MIN_HZ;

/**
 * Analog meter: an arc with the three voice ranges (low pitch on the left) and a needle.
 * The scale is logarithmic, like pitch perception. With no pitch the needle rests on the left.
 */
public class PitchGauge extends Region {
    /** Angles in degrees, counter-clockwise from 3 o'clock (JavaFX arc convention). */
    private static final double START_ANGLE = 210;
    private static final double SWEEP = 240;
    private static final double[] TICKS = {60, 80, 100, 120, 145, 175, 200, 250, 300};

    private final Canvas canvas = new Canvas();
    private double pitchHz = Double.NaN;

    public PitchGauge() {
        getStyleClass().add("pitch-gauge");
        getChildren().add(canvas);
    }

    public void setPitchHz(double hz) {
        this.pitchHz = hz;
        draw();
    }

    @Override protected double computePrefWidth(double h) { return 380; }
    @Override protected double computePrefHeight(double w) { return 250; }
    @Override protected double computeMinWidth(double h) { return 220; }
    @Override protected double computeMinHeight(double w) { return 150; }

    @Override
    protected void layoutChildren() {
        canvas.setWidth(getWidth());
        canvas.setHeight(getHeight());
        draw();
    }

    /** Position on the scale, 0 = left end, 1 = right end. */
    static double position(double hz) {
        double p = Math.log(hz / GAUGE_MIN_HZ) / Math.log(GAUGE_MAX_HZ / GAUGE_MIN_HZ);
        return Math.clamp(p, 0.0, 1.0);
    }

    private static double angle(double hz) {
        return START_ANGLE - SWEEP * position(hz);
    }

    private void draw() {
        double w = canvas.getWidth(), h = canvas.getHeight();
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, w, h);
        if (w < 10 || h < 10) return;

        // The arc spans 240 degrees: its height is r * (1 + sin 30) = 1.5 r.
        double r = Math.min((w - 70) / 2, (h - 40) / 1.5);
        double cx = w / 2, cy = 26 + r;
        double ringWidth = r * 0.2;
        double ringR = r - ringWidth / 2;

        // Range bands
        g.setLineCap(StrokeLineCap.BUTT);
        g.setLineWidth(ringWidth);
        for (VoiceRange range : VoiceRange.values()) {
            double from = Math.max(range.fromHz(), GAUGE_MIN_HZ);
            double to = Math.min(range.toHz(), GAUGE_MAX_HZ);
            double a0 = angle(from), a1 = angle(to);
            g.setStroke(RangeColors.of(range).interpolate(Color.WHITE, 0.25));
            g.strokeArc(cx - ringR, cy - ringR, 2 * ringR, 2 * ringR, a1, a0 - a1, ArcType.OPEN);

            // Range name inside the band's middle
            double mid = Math.toRadians((a0 + a1) / 2);
            double lr = r - ringWidth - 16;
            g.setFill(RangeColors.of(range).darker());
            g.setFont(Font.font(null, FontWeight.BOLD, 12));
            g.setTextAlign(TextAlignment.CENTER);
            g.setTextBaseline(VPos.CENTER);
            g.fillText(range.displayName(), cx + lr * Math.cos(mid), cy - lr * Math.sin(mid));
        }

        // Ticks and labels outside the ring
        g.setStroke(Color.web("#555"));
        g.setFill(Color.web("#333"));
        g.setLineWidth(1.2);
        g.setFont(Font.font(11));
        for (double hz : TICKS) {
            double a = Math.toRadians(angle(hz));
            double cos = Math.cos(a), sin = Math.sin(a);
            g.strokeLine(cx + r * cos, cy - r * sin, cx + (r + 6) * cos, cy - (r + 6) * sin);
            g.fillText(String.valueOf((int) hz), cx + (r + 18) * cos, cy - (r + 16) * sin);
        }
        g.setFill(Color.web("#777"));
        g.fillText("Hz", cx, cy + 24);

        // Needle
        boolean active = !Double.isNaN(pitchHz);
        double a = Math.toRadians(active ? angle(pitchHz) : START_ANGLE);
        double len = r - 4;
        g.setLineCap(StrokeLineCap.ROUND);
        g.setLineWidth(3.5);
        g.setStroke(active ? Color.web("#222") : Color.web("#bbb"));
        g.strokeLine(cx, cy, cx + len * Math.cos(a), cy - len * Math.sin(a));
        g.setFill(active ? Color.web("#222") : Color.web("#bbb"));
        g.fillOval(cx - 8, cy - 8, 16, 16);
    }
}
