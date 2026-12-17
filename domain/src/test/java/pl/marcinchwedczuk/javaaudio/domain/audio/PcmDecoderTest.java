package pl.marcinchwedczuk.javaaudio.domain.audio;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PcmDecoderTest {
    @Test
    void decodes_16_bit_little_endian() {
        byte[] in = {0x00, 0x40, (byte) 0x00, (byte) 0x80, (byte) 0xff, 0x7f};
        float[] out = new float[3];
        assertThat(PcmDecoder.decode(in, in.length, 16, out)).isEqualTo(3);
        assertThat(out).containsExactly(0.5f, -1f, 32767 / 32768f);
    }

    @Test
    void decodes_24_bit_little_endian() {
        byte[] in = {0x00, 0x00, 0x40, 0x00, 0x00, (byte) 0x80, (byte) 0xff, (byte) 0xff, (byte) 0xff};
        float[] out = new float[3];
        assertThat(PcmDecoder.decode(in, in.length, 24, out)).isEqualTo(3);
        assertThat(out).containsExactly(0.5f, -1f, -1 / 8_388_608f);
    }

    @Test
    void round_trips_with_encoder_at_24_bit() {
        float[] samples = {0.25f, -0.75f, 0.001f};
        byte[] bytes = new byte[9];
        new PcmEncoder(24).encode(samples, 3, bytes);
        float[] back = new float[3];
        PcmDecoder.decode(bytes, 9, 24, back);
        for (int i = 0; i < 3; i++) assertThat(back[i]).isCloseTo(samples[i], org.assertj.core.api.Assertions.within(1e-6f));
    }
}
