package pl.marcinchwedczuk.javaaudio.domain.audio;

/**
 * Produces mono samples for an {@link AudioStream}.
 * Both methods are called only from the stream's audio thread.
 */
public interface AudioSource {
    /** Fills {@code buffer[offset .. offset + length)} with samples in {@code [-1, 1]}. */
    void render(float[] buffer, int offset, int length);

    /**
     * Whether the source has faded out completely. After {@link AudioStream#close()}
     * the stream keeps playing until the source is silent, so stopping does not click.
     */
    boolean isSilent();
}
