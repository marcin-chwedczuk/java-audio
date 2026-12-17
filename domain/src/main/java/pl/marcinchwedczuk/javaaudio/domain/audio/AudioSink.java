package pl.marcinchwedczuk.javaaudio.domain.audio;

/**
 * Receives samples from an input {@link AudioStream}.
 * {@link #consume} is called only from the stream's audio thread.
 */
public interface AudioSink {
    /**
     * Called once, before the first {@link #consume}, with the format the stream
     * actually uses (it may be a fallback from the requested formats).
     */
    default void prepare(StreamFormat format) { }

    /**
     * Receives {@code buffer[offset .. offset + length)}: samples in {@code [-1, 1]},
     * interleaved for multi-channel formats.
     */
    void consume(float[] buffer, int offset, int length);
}
