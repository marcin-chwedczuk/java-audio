package pl.marcinchwedczuk.javaaudio.domain.audio;

/**
 * Converts float samples in {@code [-1, 1]} to signed little-endian PCM.
 * <p>
 * 16-bit output uses TPDF dither (triangular noise of +-1 LSB). Without it, very quiet
 * signals (e.g. hearing-test tones near -90 dBFS) would be only a few LSB tall and get
 * distorted into harmonics; with dither they stay clean sines in a little noise.
 * 24-bit output is not dithered: its quantization noise (about -144 dBFS)
 * is far below anything audible.
 */
final class PcmEncoder {
    private final int bits;
    private long seed = 0x9E3779B97F4A7C15L;

    PcmEncoder(int bits) {
        if (bits != 16 && bits != 24) throw new IllegalArgumentException("bits: " + bits);
        this.bits = bits;
    }

    void encode(float[] samples, int count, byte[] out) {
        if (bits == 16) {
            for (int i = 0; i < count; i++) {
                double x = Math.clamp(samples[i], -1f, 1f) * 32767.0 + (random() - random());
                int v = (int) Math.clamp(Math.round(x), -32768, 32767);
                out[2 * i] = (byte) v;
                out[2 * i + 1] = (byte) (v >> 8);
            }
        } else {
            for (int i = 0; i < count; i++) {
                int v = (int) Math.round(Math.clamp(samples[i], -1f, 1f) * 8_388_607.0);
                out[3 * i] = (byte) v;
                out[3 * i + 1] = (byte) (v >> 8);
                out[3 * i + 2] = (byte) (v >> 16);
            }
        }
    }

    /** Uniform in [0, 1), xorshift64* - fast and good enough for dither. */
    private double random() {
        seed ^= seed >>> 12;
        seed ^= seed << 25;
        seed ^= seed >>> 27;
        return ((seed * 0x2545F4914F6CDD1DL) >>> 11) * 0x1.0p-53;
    }
}
