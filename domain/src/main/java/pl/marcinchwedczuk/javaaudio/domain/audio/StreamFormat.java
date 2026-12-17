package pl.marcinchwedczuk.javaaudio.domain.audio;

/**
 * Format of an output stream: PCM, signed, little-endian, interleaved channels.
 *
 * @param sampleRate    frames per second, e.g. 48000
 * @param channels      1 = mono, 2 = stereo (channel 0 = left, 1 = right)
 * @param bitsPerSample 16 or 24
 */
public record StreamFormat(float sampleRate, int channels, int bitsPerSample) {
    public static final StreamFormat MONO_48K_16 = new StreamFormat(48_000f, 1, 16);

    public StreamFormat {
        if (!(sampleRate > 0)) throw new IllegalArgumentException("sampleRate must be > 0");
        if (channels != 1 && channels != 2) throw new IllegalArgumentException("channels must be 1 or 2");
        if (bitsPerSample != 16 && bitsPerSample != 24) throw new IllegalArgumentException("bitsPerSample must be 16 or 24");
    }

    @Override
    public String toString() {
        return String.format("%s kHz, %d-bit, %s",
                sampleRate % 1000 == 0 ? String.valueOf((int) (sampleRate / 1000)) : String.valueOf(sampleRate / 1000),
                bitsPerSample, channels == 1 ? "mono" : "stereo");
    }
}
