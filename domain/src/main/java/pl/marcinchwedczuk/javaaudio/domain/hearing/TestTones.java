package pl.marcinchwedczuk.javaaudio.domain.hearing;

/**
 * Tone output used by the hearing tests. Implemented by {@link TestToneSource};
 * tests use a fake that records the calls.
 */
public interface TestTones {
    void playBurst(Ear ear, double frequency, double levelDbfs);

    void playSweep(Ear ear, double fromHz, double toHz, double octavesPerSecond, double levelDbfs);

    void stop();
}
