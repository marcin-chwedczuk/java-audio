module pl.marcinchwedczuk.javaaudio.domain {
    // javax.sound.sampled
    requires java.desktop;

    exports pl.marcinchwedczuk.javaaudio.domain.audio;
    exports pl.marcinchwedczuk.javaaudio.domain.wave;
}
