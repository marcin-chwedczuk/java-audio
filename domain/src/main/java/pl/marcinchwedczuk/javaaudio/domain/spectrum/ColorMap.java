package pl.marcinchwedczuk.javaaudio.domain.spectrum;

/**
 * Maps a normalized level ({@code 0} = quietest shown, {@code 1} = loudest) to a color.
 * Each map is defined by evenly spaced color stops, interpolated into a 256-entry table.
 */
public enum ColorMap {
    /** Radio/SDR waterfall look: black, blue, cyan, green, yellow, red, white. */
    CLASSIC("Classic (SDR)",
            0x000000, 0x000060, 0x0000c8, 0x0080ff, 0x00e0e0, 0x00d000, 0xe8e800, 0xff8000, 0xff0000, 0xffffff),

    /** Perceptually uniform, readable in grayscale (approximation of matplotlib's "inferno"). */
    INFERNO("Inferno",
            0x000004, 0x1b0c41, 0x4a0c6b, 0x781c6d, 0xa52c60, 0xcf4446, 0xed6925, 0xfb9b06, 0xf7d13d, 0xfcffa4),

    /** Perceptually uniform, colorblind-friendly (approximation of matplotlib's "viridis"). */
    VIRIDIS("Viridis",
            0x440154, 0x482878, 0x3e4989, 0x31688e, 0x26828e, 0x1f9e89, 0x35b779, 0x6ece58, 0xb5de2b, 0xfde725),

    GRAYSCALE("Grayscale", 0x000000, 0xffffff);

    private final String displayName;
    private final int[] table = new int[256];

    ColorMap(String displayName, int... stops) {
        this.displayName = displayName;
        for (int i = 0; i < table.length; i++) {
            double pos = (double) i / (table.length - 1) * (stops.length - 1);
            int s = Math.min((int) pos, stops.length - 2);
            double t = pos - s;
            table[i] = 0xff000000 | lerp(stops[s], stops[s + 1], t);
        }
    }

    public String displayName() {
        return displayName;
    }

    /** Opaque ARGB color for {@code value} in {@code [0, 1]} (clamped). */
    public int argb(double value) {
        if (Double.isNaN(value)) value = 0;
        int i = (int) Math.round(Math.clamp(value, 0.0, 1.0) * (table.length - 1));
        return table[i];
    }

    private static int lerp(int c0, int c1, double t) {
        int r = (int) Math.round(((c0 >> 16) & 0xff) * (1 - t) + ((c1 >> 16) & 0xff) * t);
        int g = (int) Math.round(((c0 >> 8) & 0xff) * (1 - t) + ((c1 >> 8) & 0xff) * t);
        int b = (int) Math.round((c0 & 0xff) * (1 - t) + (c1 & 0xff) * t);
        return (r << 16) | (g << 8) | b;
    }
}
