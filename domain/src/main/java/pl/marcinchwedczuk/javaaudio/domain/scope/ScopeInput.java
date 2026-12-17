package pl.marcinchwedczuk.javaaudio.domain.scope;

import pl.marcinchwedczuk.javaaudio.domain.audio.AudioSink;
import pl.marcinchwedczuk.javaaudio.domain.audio.StreamFormat;

/** Records an input stream into a {@link SampleRing}. */
public final class ScopeInput implements AudioSink {
    /** Recent audio kept: the longest screen (1 s) plus room for measurements and trigger search. */
    public static final double BUFFER_SECONDS = 3;

    private volatile SampleRing ring;

    @Override
    public void prepare(StreamFormat format) {
        ring = new SampleRing(format.channels(), (int) (BUFFER_SECONDS * format.sampleRate()), format.sampleRate());
    }

    @Override
    public void consume(float[] buffer, int offset, int length) {
        ring.write(buffer, offset, length);
    }

    /** Null until the stream is prepared. */
    public SampleRing ring() {
        return ring;
    }
}
