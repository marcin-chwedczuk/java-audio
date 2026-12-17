package pl.marcinchwedczuk.javaaudio.domain.wave;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static pl.marcinchwedczuk.javaaudio.domain.wave.Interpolation.LINEAR;
import static pl.marcinchwedczuk.javaaudio.domain.wave.Interpolation.SMOOTH;
import static pl.marcinchwedczuk.javaaudio.domain.wave.Interpolation.STEP;

class WaveShapeTest {
    private static WavePoint p(double x, double y) {
        return new WavePoint(x, y);
    }

    @Nested
    class Validation {
        @Test
        void flat_wave_has_two_endpoints() {
            WaveShape flat = WaveShape.flat();

            assertThat(flat.points()).containsExactly(p(0, 0), p(1, 0));
            assertThat(flat.valueAt(0.3)).isEqualTo(0.0);
        }

        @Test
        void requires_at_least_two_points() {
            assertThatThrownBy(() -> WaveShape.of(LINEAR, p(0, 0)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void requires_endpoints_at_0_and_1() {
            assertThatThrownBy(() -> WaveShape.of(LINEAR, p(0.1, 0), p(1, 0)))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> WaveShape.of(LINEAR, p(0, 0), p(0.9, 0)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void requires_endpoints_with_same_y() {
            assertThatThrownBy(() -> WaveShape.of(LINEAR, p(0, 0), p(1, 0.5)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void requires_sorted_points() {
            assertThatThrownBy(() -> WaveShape.of(LINEAR, p(0, 0), p(0.6, 1), p(0.4, -1), p(1, 0)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void allows_two_but_not_three_points_with_same_x() {
            WaveShape.of(LINEAR, p(0, 0), p(0.5, 1), p(0.5, -1), p(1, 0));

            assertThatThrownBy(() -> WaveShape.of(LINEAR,
                    p(0, 0), p(0.5, 1), p(0.5, 0), p(0.5, -1), p(1, 0)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void does_not_allow_three_points_with_same_x_across_cycle_boundary() {
            // (1, 0.5) + endpoints at x=1/x=0 + (0, -0.5) => three points at the boundary.
            assertThatThrownBy(() -> WaveShape.of(LINEAR,
                    p(0, 0), p(0, -0.5), p(0.5, 0), p(1, 0.5), p(1, 0)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void wave_point_validates_range() {
            assertThatThrownBy(() -> p(1.1, 0)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> p(0.5, -1.1)).isInstanceOf(IllegalArgumentException.class);
            assertThat(WavePoint.clamped(2, -3)).isEqualTo(p(1, -1));
        }
    }

    @Nested
    class Editing {
        private final WaveShape triangle = WaveShape.of(LINEAR,
                p(0, 0), p(0.25, 1), p(0.75, -1), p(1, 0));

        @Test
        void moving_an_endpoint_moves_both_endpoints_vertically_only() {
            WaveShape moved = triangle.withPointMoved(0, 0.3, 0.5);

            assertThat(moved.point(0)).isEqualTo(p(0, 0.5));
            assertThat(moved.point(3)).isEqualTo(p(1, 0.5));

            WaveShape movedViaLast = triangle.withPointMoved(3, 0.2, -0.7);
            assertThat(movedViaLast.point(0)).isEqualTo(p(0, -0.7));
            assertThat(movedViaLast.point(3)).isEqualTo(p(1, -0.7));
        }

        @Test
        void inner_point_cannot_pass_its_neighbours() {
            assertThat(triangle.withPointMoved(1, 0.9, 0.5).point(1)).isEqualTo(p(0.75, 0.5));
            assertThat(triangle.withPointMoved(2, 0.1, 0.5).point(2)).isEqualTo(p(0.25, 0.5));
        }

        @Test
        void moved_point_is_clamped_to_valid_range() {
            assertThat(triangle.withPointMoved(1, 0.3, 7).point(1)).isEqualTo(p(0.3, 1));
            assertThat(triangle.withPointMoved(0, 0, -7).point(0)).isEqualTo(p(0, -1));
        }

        @Test
        void moving_a_point_onto_a_vertical_edge_keeps_at_most_two_points_per_x() {
            WaveShape saw = WavePreset.SAWTOOTH.shape();  // (0,0) (0.5,1) (0.5,-1) (1,0)
            WaveShape withExtra = saw.withPointAdded(0.25, 0.5);  // index 1

            WaveShape moved = withExtra.withPointMoved(1, 0.5, 0.5);

            assertThat(moved.point(1).x()).isLessThan(0.5);
        }

        @Test
        void adding_a_point_inserts_it_in_x_order_and_splits_segment() {
            WaveShape added = triangle.withInterpolation(STEP).withPointAdded(0.5, 0.2);

            assertThat(added.points()).containsExactly(
                    p(0, 0), p(0.25, 1), p(0.5, 0.2), p(0.75, -1), p(1, 0));
            assertThat(added.interpolation()).isEqualTo(STEP);
        }

        @Test
        void insertion_index_matches_added_point() {
            assertThat(triangle.insertionIndex(0.1)).isEqualTo(1);
            assertThat(triangle.insertionIndex(0.5)).isEqualTo(2);
            assertThat(triangle.insertionIndex(0.99)).isEqualTo(3);
        }

        @Test
        void adding_a_point_on_a_vertical_edge_moves_it_slightly() {
            WaveShape saw = WavePreset.SAWTOOTH.shape();

            WaveShape added = saw.withPointAdded(0.5, 0.0);

            assertThat(added.pointCount()).isEqualTo(5);
            assertThat(added.point(3).x()).isGreaterThan(0.5);
        }

        @Test
        void removing_a_point_merges_segments() {
            WaveShape removed = triangle.withPointRemoved(1);

            assertThat(removed.points()).containsExactly(p(0, 0), p(0.75, -1), p(1, 0));
        }

        @Test
        void endpoints_cannot_be_removed() {
            assertThat(triangle.isRemovable(0)).isFalse();
            assertThat(triangle.isRemovable(3)).isFalse();
            assertThat(triangle.isRemovable(1)).isTrue();

            assertThatThrownBy(() -> triangle.withPointRemoved(0))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void edits_do_not_modify_original() {
            triangle.withPointMoved(1, 0.3, 0.3);
            triangle.withPointAdded(0.5, 0.5);
            triangle.withPointRemoved(1);

            assertThat(triangle.points()).containsExactly(p(0, 0), p(0.25, 1), p(0.75, -1), p(1, 0));
        }

        @Test
        void interpolation_returns_interpolation_shared_by_all_segments() {
            assertThat(triangle.withInterpolation(SMOOTH).interpolation()).isEqualTo(SMOOTH);
        }
    }

    @Nested
    class Evaluation {
        private final WaveShape triangle = WaveShape.of(LINEAR,
                p(0, 0), p(0.25, 1), p(0.75, -1), p(1, 0));

        @Test
        void linear_interpolates_between_points() {
            assertThat(triangle.valueAt(0.0)).isEqualTo(0.0);
            assertThat(triangle.valueAt(0.125)).isCloseTo(0.5, within(1e-12));
            assertThat(triangle.valueAt(0.25)).isCloseTo(1.0, within(1e-12));
            assertThat(triangle.valueAt(0.5)).isCloseTo(0.0, within(1e-12));
        }

        @Test
        void phase_wraps_around() {
            assertThat(triangle.valueAt(1.125)).isCloseTo(0.5, within(1e-12));
            assertThat(triangle.valueAt(-0.875)).isCloseTo(0.5, within(1e-12));
            assertThat(triangle.valueAt(1.0)).isCloseTo(triangle.valueAt(0.0), within(1e-12));
        }

        @Test
        void step_holds_value_of_left_point() {
            WaveShape step = triangle.withInterpolation(STEP);

            assertThat(step.valueAt(0.1)).isEqualTo(0.0);
            assertThat(step.valueAt(0.25)).isEqualTo(1.0);
            assertThat(step.valueAt(0.7)).isEqualTo(1.0);
            assertThat(step.valueAt(0.8)).isEqualTo(-1.0);
        }

        @Test
        void vertical_edge_jumps_at_its_x() {
            WaveShape square = WavePreset.SQUARE.shape();

            assertThat(square.valueAt(0.2499)).isEqualTo(1.0);
            assertThat(square.valueAt(0.25)).isEqualTo(-1.0);
            assertThat(square.valueAt(0.7499)).isEqualTo(-1.0);
            assertThat(square.valueAt(0.75)).isEqualTo(1.0);
        }

        @Test
        void smooth_passes_through_all_points() {
            WaveShape smooth = WaveShape.of(SMOOTH,
                    p(0, 0.2), p(0.1, 0.9), p(0.4, -0.3), p(0.45, -0.8), p(0.8, 0.5), p(1, 0.2));

            for (WavePoint pt : smooth.points().subList(0, smooth.pointCount() - 1)) {
                assertThat(smooth.valueAt(pt.x())).isCloseTo(pt.y(), within(1e-12));
            }
        }

        @Test
        void smooth_never_overshoots_neighbouring_points() {
            var random = new Random(42);
            for (int round = 0; round < 200; round++) {
                WaveShape shape = randomShape(random, SMOOTH);

                for (int i = 0; i < shape.pointCount() - 1; i++) {
                    WavePoint a = shape.point(i), b = shape.point(i + 1);
                    if (a.x() == b.x()) continue;
                    double lo = Math.min(a.y(), b.y()), hi = Math.max(a.y(), b.y());

                    for (int k = 0; k <= 50; k++) {
                        double x = a.x() + (b.x() - a.x()) * k / 50.0;
                        if (x >= 1.0) continue;
                        assertThat(shape.valueAt(x)).isBetween(lo - 1e-9, hi + 1e-9);
                    }
                }
            }
        }

        @Test
        void smooth_is_smooth_across_cycle_boundary() {
            // Asymmetric shape: a non-periodic spline would have a corner at x = 0 / 1.
            WaveShape smooth = WaveShape.of(SMOOTH,
                    p(0, 0), p(0.2, 0.9), p(0.6, -0.4), p(0.8, -0.9), p(1, 0));

            double eps = 1e-6;
            double slopeBefore = (smooth.valueAt(1.0) - smooth.valueAt(1.0 - eps)) / eps;
            double slopeAfter = (smooth.valueAt(eps) - smooth.valueAt(0.0)) / eps;

            assertThat(slopeBefore).isCloseTo(slopeAfter, within(1e-3));
        }

        @Test
        void smooth_keeps_straight_lines_straight() {
            WaveShape saw = WavePreset.SAWTOOTH.shape().withInterpolation(SMOOTH);

            assertThat(saw.valueAt(0.25)).isCloseTo(0.5, within(1e-12));
            assertThat(saw.valueAt(0.75)).isCloseTo(-0.5, within(1e-12));
        }

        @Test
        void smooth_flat_line_stays_flat() {
            WaveShape flat = WaveShape.of(SMOOTH, p(0, 0.3), p(0.5, 0.3), p(1, 0.3));

            assertThat(flat.valueAt(0.123)).isCloseTo(0.3, within(1e-12));
        }

        private static WaveShape randomShape(Random random, Interpolation interpolation) {
            int inner = random.nextInt(8);
            double endY = random.nextDouble(-1, 1);

            var xs = new ArrayList<Double>();
            for (int i = 0; i < inner; i++) xs.add(random.nextDouble());
            xs.sort(null);

            List<WavePoint> pts = new ArrayList<>();
            pts.add(p(0, endY));
            for (double x : xs) pts.add(p(x, random.nextDouble(-1, 1)));
            pts.add(p(1, endY));
            return WaveShape.of(interpolation, pts);
        }
    }
}
