package pl.marcinchwedczuk.javaaudio.domain.spectrum;

import java.util.ArrayDeque;

/**
 * The most recent spectrum frames, newest first, bounded both by frame count
 * and by total number of stored levels (large FFTs use a lot of memory).
 * Not thread safe: used from the UI thread.
 */
public final class SpectrumHistory {
    private final int maxFrames;
    private final long maxLevels;

    private final ArrayDeque<SpectrumFrame> frames = new ArrayDeque<>();
    private long storedLevels = 0;

    public SpectrumHistory(int maxFrames, long maxLevels) {
        this.maxFrames = maxFrames;
        this.maxLevels = maxLevels;
    }

    public void add(SpectrumFrame frame) {
        frames.addFirst(frame);
        storedLevels += frame.levelsDb().length;
        while (frames.size() > maxFrames || (storedLevels > maxLevels && frames.size() > 1)) {
            storedLevels -= frames.removeLast().levelsDb().length;
        }
    }

    public int size() {
        return frames.size();
    }

    public boolean isEmpty() {
        return frames.isEmpty();
    }

    /** {@code 0} = newest. */
    public SpectrumFrame fromNewest(int index) {
        if (index < 0 || index >= frames.size()) throw new IndexOutOfBoundsException(index);
        // ArrayDeque has no indexed access; iterate (history is read rarely: redraws, mouse readout).
        var it = frames.iterator();
        for (int i = 0; i < index; i++) it.next();
        return it.next();
    }

    public Iterable<SpectrumFrame> newestFirst() {
        return frames;
    }

    public SpectrumFrame newest() {
        return frames.peekFirst();
    }

    public void clear() {
        frames.clear();
        storedLevels = 0;
    }
}
