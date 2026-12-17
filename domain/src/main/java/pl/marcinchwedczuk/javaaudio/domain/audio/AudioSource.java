package pl.marcinchwedczuk.javaaudio.domain.audio;

/**
 * Produces samples for an {@link AudioStream}.
 * {@link #render} and {@link #isSilent()} are called only from the stream's audio thread.
 */
public interface AudioSource {
    /**
     * Called once, before the first {@link #render}, with the format the stream
     * actually uses (it may be a fallback from the requested formats).
     */
    default void prepare(StreamFormat format) { }

    /**
     * Fills {@code buffer[offset .. offset + length)} with samples in {@code [-1, 1]}.
     * For multi-channel formats samples are interleaved (L, R, L, R, ...) and
     * {@code length} is a multiple of the channel count.
     */
    void render(float[] buffer, int offset, int length);

    /**
     * Whether the source has faded out completely. After {@link AudioStream#close()}
     * the stream keeps playing until the source is silent, so stopping does not click.
     */
    boolean isSilent();
}
