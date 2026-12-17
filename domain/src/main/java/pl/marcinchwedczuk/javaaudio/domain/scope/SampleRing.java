package pl.marcinchwedczuk.javaaudio.domain.scope;

/**
 * Circular buffer of the most recent samples, per channel.
 * Written by the audio thread, read by the UI thread; access is synchronized
 * (both sides hold the lock only for a short array copy).
 */
public final class SampleRing {
    private final int channels;
    private final int capacity;
    private final double sampleRate;
    private final float[][] data;
    private long written = 0;

    public SampleRing(int channels, int capacity, double sampleRate) {
        this.channels = channels;
        this.capacity = capacity;
        this.sampleRate = sampleRate;
        this.data = new float[channels][capacity];
    }

    public int channels() { return channels; }
    public int capacity() { return capacity; }
    public double sampleRate() { return sampleRate; }

    /** Appends interleaved frames. */
    public synchronized void write(float[] interleaved, int offset, int length) {
        int frames = length / channels;
        for (int f = 0; f < frames; f++) {
            int pos = (int) ((written + f) % capacity);
            for (int c = 0; c < channels; c++) {
                data[c][pos] = interleaved[offset + f * channels + c];
            }
        }
        written += frames;
    }

    /** Total frames written so far; frame {@code i} is the i-th frame ever written. */
    public synchronized long written() {
        return written;
    }

    /** Index of the oldest frame still in the buffer. */
    public synchronized long oldest() {
        return Math.max(0, written - capacity);
    }

    /**
     * Copies frames {@code [from, from + count)} of every channel into {@code dest[channel][0..count)}.
     *
     * @return false if some of the frames are not (or no longer) in the buffer
     */
    public synchronized boolean copy(long from, int count, float[][] dest) {
        if (from < Math.max(0, written - capacity) || from + count > written || count > capacity) return false;
        for (int c = 0; c < channels; c++) {
            int start = (int) (from % capacity);
            int first = Math.min(count, capacity - start);
            System.arraycopy(data[c], start, dest[c], 0, first);
            System.arraycopy(data[c], 0, dest[c], first, count - first);
        }
        return true;
    }
}
