package pl.marcinchwedczuk.javaaudio.domain.scope;

/**
 * Automatic measurements of one channel, in full-scale (FS) units.
 *
 * @param frequencyHz NaN when fewer than two cycles were seen
 * @param dutyCycle   fraction of each period above the mean level; NaN with frequency
 */
public record ChannelMeasurement(double frequencyHz, double min, double max,
                                 double mean, double rms, double dutyCycle) {
    public double peakToPeak() {
        return max - min;
    }

    /**
     * Measures over whole periods (rising crossings of the mean, with hysteresis).
     * Like a scope's frequency counter, it assumes one crossing per period:
     * waves that cross their mean several times per period read too high.
     */
    public static ChannelMeasurement of(float[] x, int count, double sampleRate) {
        if (count == 0) return new ChannelMeasurement(Double.NaN, 0, 0, 0, 0, Double.NaN);
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY, sum = 0, sumSq = 0;
        for (int i = 0; i < count; i++) {
            min = Math.min(min, x[i]);
            max = Math.max(max, x[i]);
            sum += x[i];
            sumSq += (double) x[i] * x[i];
        }
        double mean = sum / count;
        double rms = Math.sqrt(sumSq / count);

        // Rising crossings of the mean
        double hyst = 0.1 * (max - min) / 2;
        double first = Double.NaN, last = Double.NaN;
        int crossings = 0;
        boolean armed = false;
        for (int i = 1; i < count; i++) {
            if (x[i] < mean - hyst) armed = true;
            if (armed && x[i - 1] < mean && x[i] >= mean) {
                double t = (i - 1) + (mean - x[i - 1]) / (x[i] - x[i - 1]);
                if (crossings == 0) first = t;
                last = t;
                crossings++;
                armed = false;
            }
        }
        if (crossings < 2 || max - min < 1e-6) {
            return new ChannelMeasurement(Double.NaN, min, max, mean, rms, Double.NaN);
        }
        double period = (last - first) / (crossings - 1);

        int above = 0, total = 0;
        for (int i = (int) Math.ceil(first); i < last; i++) {
            if (x[i] > mean) above++;
            total++;
        }
        return new ChannelMeasurement(sampleRate / period, min, max, mean, rms, above / (double) total);
    }
}
