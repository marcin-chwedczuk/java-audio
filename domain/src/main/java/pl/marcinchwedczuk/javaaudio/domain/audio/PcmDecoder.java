package pl.marcinchwedczuk.javaaudio.domain.audio;

/** Converts signed little-endian PCM (16 or 24 bit) to float samples in {@code [-1, 1)}. */
final class PcmDecoder {
    private PcmDecoder() { }

    /** @return number of samples decoded */
    static int decode(byte[] in, int byteCount, int bits, float[] out) {
        if (bits == 16) {
            int n = byteCount / 2;
            for (int i = 0; i < n; i++) {
                int v = (short) ((in[2 * i] & 0xff) | (in[2 * i + 1] << 8));
                out[i] = v / 32768f;
            }
            return n;
        } else if (bits == 24) {
            int n = byteCount / 3;
            for (int i = 0; i < n; i++) {
                int v = (in[3 * i] & 0xff) | ((in[3 * i + 1] & 0xff) << 8) | (in[3 * i + 2] << 16);
                out[i] = v / 8_388_608f;
            }
            return n;
        }
        throw new IllegalArgumentException("bits: " + bits);
    }
}
