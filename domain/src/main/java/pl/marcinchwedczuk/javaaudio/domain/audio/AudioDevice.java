package pl.marcinchwedczuk.javaaudio.domain.audio;

import java.util.Objects;

/**
 * An audio device (e.g. built-in speakers, USB audio interface).
 *
 * @param id   stable identifier, used to find the device again after a refresh
 * @param name human-readable name
 */
public record AudioDevice(String id, String name) {
    /** The operating system's default device. */
    public static final AudioDevice SYSTEM_DEFAULT = new AudioDevice("system-default", "System default");

    public AudioDevice {
        Objects.requireNonNull(id);
        Objects.requireNonNull(name);
    }

    @Override
    public String toString() {
        return name;
    }
}
