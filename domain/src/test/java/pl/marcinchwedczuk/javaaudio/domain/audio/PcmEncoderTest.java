package pl.marcinchwedczuk.javaaudio.domain.audio;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PcmEncoderTest {
    @Test
    void encodes_24_bit_little_endian() {
        byte[] out = new byte[9];
        new PcmEncoder(24).encode(new float[]{1f, -1f, 0f}, 3, out);

        assertThat(decode24(out, 0)).isEqualTo(8_388_607);
        assertThat(decode24(out, 1)).isEqualTo(-8_388_607);
        assertThat(decode24(out, 2)).isZero();
    }

    @Test
    void sixteen_bit_dither_keeps_quiet_sine_undistorted() {
        // -90 dBFS sine is ~1 LSB at 16 bit: without dither it becomes a square-ish wave.
        int n = 48_000;
        double amp = Math.pow(10, -90 / 20.0);
        float[] in = new float[n];
        for (int i = 0; i < n; i++) in[i] = (float) (amp * Math.sin(2 * Math.PI * 1000 * i / 48_000.0));
        byte[] out = new byte[2 * n];
        new PcmEncoder(16).encode(in, n, out);

        // Correlate with the sine (fundamental) and with its 3rd harmonic.
        double fund = 0, third = 0;
        for (int i = 0; i < n; i++) {
            int v = (short) ((out[2 * i] & 0xff) | (out[2 * i + 1] << 8));
            fund += v * Math.sin(2 * Math.PI * 1000 * i / 48_000.0);
            third += v * Math.sin(2 * Math.PI * 3000 * i / 48_000.0);
        }
        fund = 2 * fund / n / 32767.0;
        third = 2 * third / n / 32767.0;

        assertThat(fund).isCloseTo(amp, within(amp * 0.1));
        assertThat(Math.abs(third)).isLessThan(amp * 0.1);
    }

    private static int decode24(byte[] b, int i) {
        return (b[3 * i] & 0xff) | ((b[3 * i + 1] & 0xff) << 8) | (b[3 * i + 2] << 16);
    }
}
