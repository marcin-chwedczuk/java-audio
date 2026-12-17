package pl.marcinchwedczuk.javaaudio.domain.audio;

/**
 * An audio device could not be used, e.g. it is busy, unplugged or does not
 * support the requested format. The message is meant to be shown to the user.
 */
public class AudioDeviceException extends Exception {
    public AudioDeviceException(String message, Throwable cause) {
        super(message, cause);
    }
}
