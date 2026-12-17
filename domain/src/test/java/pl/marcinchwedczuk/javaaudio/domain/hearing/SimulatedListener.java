package pl.marcinchwedczuk.javaaudio.domain.hearing;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleBiFunction;

/**
 * A listener with known hearing, for testing the procedures end to end.
 * Records the tones played and decides whether they are heard.
 */
class SimulatedListener implements TestTones {
    record Burst(Ear ear, double frequency, double levelDbfs) { }

    record SweepCall(Ear ear, double fromHz, double toHz) { }

    /** Threshold in dBFS for (ear, frequency). */
    private final ToDoubleBiFunction<Ear, Double> thresholds;

    final List<Burst> bursts = new ArrayList<>();
    final List<SweepCall> sweeps = new ArrayList<>();
    int stops = 0;

    SimulatedListener(ToDoubleBiFunction<Ear, Double> thresholds) {
        this.thresholds = thresholds;
    }

    boolean hears(Ear ear, double frequency, double levelDbfs) {
        return levelDbfs >= thresholds.applyAsDouble(ear, frequency);
    }

    Burst lastBurst() {
        return bursts.isEmpty() ? null : bursts.getLast();
    }

    @Override
    public void playBurst(Ear ear, double frequency, double levelDbfs) {
        bursts.add(new Burst(ear, frequency, levelDbfs));
    }

    @Override
    public void playSweep(Ear ear, double fromHz, double toHz, double octavesPerSecond, double levelDbfs) {
        sweeps.add(new SweepCall(ear, fromHz, toHz));
    }

    @Override
    public void stop() {
        stops++;
    }
}
