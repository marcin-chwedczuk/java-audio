package pl.marcinchwedczuk.javaaudio.gui.tools.tonegen;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import pl.marcinchwedczuk.javaaudio.domain.wave.WavePoint;
import pl.marcinchwedczuk.javaaudio.domain.wave.WaveShape;

/**
 * Interactive editor of a single wave cycle.
 * <ul>
 *     <li>Drag a point to move it.</li>
 *     <li>Double-click on an empty spot to add a point (and keep dragging it).</li>
 *     <li>Double-click or right-click a point to remove it.</li>
 * </ul>
 * The editor only displays {@link #waveShapeProperty()}; edits are sent to
 * {@link Actions} (the ViewModel), which updates the shape.
 * The beginning of the next cycle is drawn faded on the right,
 * to show how the wave joins up at the cycle boundary.
 */
public class WaveEditor extends Region {
    /** Edit commands, implemented by the ViewModel. */
    public interface Actions {
        void movePoint(int index, double x, double y);

        /** @return index of the new point or -1 */
        int addPoint(double x, double y);

        boolean removePoint(int index);
    }

    /** Part of the next cycle shown after the edited one. */
    private static final double PREVIEW = 0.25;
    private static final double PADDING = 12;
    private static final double POINT_RADIUS = 5;
    private static final double HIT_RADIUS = 9;

    private static final Color BACKGROUND = Color.WHITE;
    private static final Color PREVIEW_BACKGROUND = Color.web("#f4f4f4");
    private static final Color GRID = Color.web("#e6e6e6");
    private static final Color AXIS = Color.web("#b0b0b0");
    private static final Color CURVE = Color.web("#1f5fb0");
    private static final Color CURVE_PREVIEW = Color.web("#1f5fb0", 0.3);
    private static final Color POINT = Color.web("#d04020");
    private static final Color ENDPOINT = Color.web("#7a2410");

    private final Canvas canvas = new Canvas();
    private final ObjectProperty<WaveShape> waveShape = new SimpleObjectProperty<>(this, "waveShape", WaveShape.flat());

    private Actions actions;
    private int hoverIndex = -1;
    private int dragIndex = -1;

    public WaveEditor() {
        getStyleClass().add("wave-editor");
        getChildren().add(canvas);
        setMinSize(200, 120);
        setPrefSize(600, 260);

        waveShape.addListener((obs, o, n) -> redraw());

        addEventHandler(MouseEvent.MOUSE_PRESSED, this::onPressed);
        addEventHandler(MouseEvent.MOUSE_DRAGGED, this::onDragged);
        addEventHandler(MouseEvent.MOUSE_RELEASED, e -> dragIndex = -1);
        addEventHandler(MouseEvent.MOUSE_MOVED, e -> setHoverIndex(pointAt(e.getX(), e.getY())));
        addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            if (dragIndex < 0) setHoverIndex(-1);
        });
    }

    public ObjectProperty<WaveShape> waveShapeProperty() {
        return waveShape;
    }

    public void setActions(Actions actions) {
        this.actions = actions;
    }

    // ------------------------------------------------------------------
    // Mouse
    // ------------------------------------------------------------------

    private void onPressed(MouseEvent e) {
        if (actions == null) return;
        int hit = pointAt(e.getX(), e.getY());

        if (e.getButton() == MouseButton.SECONDARY) {
            if (hit >= 0) actions.removePoint(hit);
            setHoverIndex(-1);
            return;
        }
        if (e.getButton() != MouseButton.PRIMARY) return;

        if (e.getClickCount() == 2) {
            if (hit >= 0) {
                actions.removePoint(hit);
                dragIndex = -1;
                setHoverIndex(-1);
            } else {
                dragIndex = actions.addPoint(toWaveX(e.getX()), toWaveY(e.getY()));
                setHoverIndex(dragIndex);
            }
        } else {
            dragIndex = hit;
        }
    }

    private void onDragged(MouseEvent e) {
        if (actions == null || dragIndex < 0) return;
        actions.movePoint(dragIndex, toWaveX(e.getX()), toWaveY(e.getY()));
    }

    private void setHoverIndex(int index) {
        if (hoverIndex != index) {
            hoverIndex = index;
            setCursor(index >= 0 ? Cursor.HAND : Cursor.DEFAULT);
            redraw();
        }
    }

    /** Index of the point under the mouse, or -1. The last point wins over the first one. */
    private int pointAt(double sx, double sy) {
        WaveShape s = waveShape.get();
        int best = -1;
        double bestDist = HIT_RADIUS;
        for (int i = s.pointCount() - 1; i >= 0; i--) {
            WavePoint p = s.point(i);
            double d = Math.hypot(toScreenX(p.x()) - sx, toScreenY(p.y()) - sy);
            if (d <= bestDist) {
                best = i;
                bestDist = d;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------
    // Coordinates
    // ------------------------------------------------------------------

    private double plotWidth() { return Math.max(1, getWidth() - 2 * PADDING); }
    private double plotHeight() { return Math.max(1, getHeight() - 2 * PADDING); }

    private double toScreenX(double x) { return PADDING + x / (1 + PREVIEW) * plotWidth(); }
    private double toScreenY(double y) { return PADDING + (1 - y) / 2 * plotHeight(); }
    private double toWaveX(double sx) { return (sx - PADDING) / plotWidth() * (1 + PREVIEW); }
    private double toWaveY(double sy) { return 1 - (sy - PADDING) / plotHeight() * 2; }

    // ------------------------------------------------------------------
    // Drawing
    // ------------------------------------------------------------------

    @Override
    protected void layoutChildren() {
        double w = snapSizeX(getWidth()), h = snapSizeY(getHeight());
        if (canvas.getWidth() != w || canvas.getHeight() != h) {
            canvas.setWidth(w);
            canvas.setHeight(h);
            redraw();
        }
    }

    private void redraw() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        double w = canvas.getWidth(), h = canvas.getHeight();
        if (w <= 0 || h <= 0) return;

        g.setFill(BACKGROUND);
        g.fillRect(0, 0, w, h);

        // Next-cycle preview area.
        g.setFill(PREVIEW_BACKGROUND);
        g.fillRect(toScreenX(1), toScreenY(1), toScreenX(1 + PREVIEW) - toScreenX(1), toScreenY(-1) - toScreenY(1));

        drawGrid(g);

        WaveShape s = waveShape.get();
        drawCurve(g, s, 0, 1, CURVE, 2);
        drawCurve(g, s, 1, 1 + PREVIEW, CURVE_PREVIEW, 2);
        drawPoints(g, s);
    }

    private void drawGrid(GraphicsContext g) {
        g.setLineWidth(1);

        g.setStroke(GRID);
        for (int i = 1; i < 8 * (1 + PREVIEW); i++) {
            if (i == 8) continue;
            line(g, toScreenX(i / 8.0), toScreenY(1), toScreenX(i / 8.0), toScreenY(-1));
        }
        for (double y : new double[]{0.5, -0.5}) {
            line(g, toScreenX(0), toScreenY(y), toScreenX(1 + PREVIEW), toScreenY(y));
        }

        g.setStroke(AXIS);
        line(g, toScreenX(0), toScreenY(0), toScreenX(1 + PREVIEW), toScreenY(0));
        g.strokeRect(crisp(toScreenX(0)), crisp(toScreenY(1)),
                Math.round(toScreenX(1 + PREVIEW) - toScreenX(0)), Math.round(toScreenY(-1) - toScreenY(1)));
        line(g, toScreenX(1), toScreenY(1), toScreenX(1), toScreenY(-1));
    }

    private void drawCurve(GraphicsContext g, WaveShape s, double fromX, double toX, Color color, double width) {
        int steps = (int) Math.max(2, Math.ceil(toScreenX(toX) - toScreenX(fromX)) * 2);
        g.setStroke(color);
        g.setLineWidth(width);
        g.beginPath();
        for (int i = 0; i <= steps; i++) {
            double x = fromX + (toX - fromX) * i / steps;
            // At the very end of the cycle use the value "just before" 1.0,
            // so a step/edge at the end is drawn on the correct side.
            double v = (i == steps && toX == 1.0) ? s.point(s.pointCount() - 1).y() : s.valueAt(x);
            double sx = toScreenX(x), sy = toScreenY(v);
            if (i == 0) g.moveTo(sx, sy);
            else g.lineTo(sx, sy);
        }
        g.stroke();
    }

    private void drawPoints(GraphicsContext g, WaveShape s) {
        for (int i = 0; i < s.pointCount(); i++) {
            WavePoint p = s.point(i);
            boolean highlighted = i == hoverIndex || i == dragIndex
                    // Endpoints move together, so highlight both.
                    || (s.isEndpoint(i) && (s.isEndpoint(hoverIndex) || s.isEndpoint(dragIndex)));
            double r = highlighted ? POINT_RADIUS + 2 : POINT_RADIUS;
            double sx = toScreenX(p.x()), sy = toScreenY(p.y());

            g.setFill(s.isEndpoint(i) ? ENDPOINT : POINT);
            if (s.isEndpoint(i)) {
                g.fillRect(sx - r, sy - r, 2 * r, 2 * r);
            } else {
                g.fillOval(sx - r, sy - r, 2 * r, 2 * r);
            }
        }
    }

    private static void line(GraphicsContext g, double x1, double y1, double x2, double y2) {
        g.strokeLine(crisp(x1), crisp(y1), crisp(x2), crisp(y2));
    }

    /** Aligns 1px lines to the pixel grid so they are sharp. */
    private static double crisp(double v) {
        return Math.round(v) + 0.5;
    }
}
