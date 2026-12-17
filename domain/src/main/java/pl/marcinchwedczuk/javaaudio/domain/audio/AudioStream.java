package pl.marcinchwedczuk.javaaudio.domain.audio;

/**
 * A running output stream that plays an {@link AudioSource} on a device.
 */
public interface AudioStream extends AutoCloseable {
    /** The format actually used by the stream. */
    StreamFormat format();

    /**
     * Stops the stream without blocking: the stream keeps playing until its source
     * is silent (or a short timeout passes), then releases the device.
     * Calling it more than once has no effect.
     */
    @Override
    void close();
}
