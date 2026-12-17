module pl.marcinchwedczuk.javaaudio.domain {
    // javax.sound.sampled
    requires java.desktop;

    exports pl.marcinchwedczuk.javaaudio.domain.audio;
    exports pl.marcinchwedczuk.javaaudio.domain.hearing;
    exports pl.marcinchwedczuk.javaaudio.domain.pitch;
    exports pl.marcinchwedczuk.javaaudio.domain.scope;
    exports pl.marcinchwedczuk.javaaudio.domain.spectrum;
    exports pl.marcinchwedczuk.javaaudio.domain.wave;
}
