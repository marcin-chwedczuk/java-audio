package pl.marcinchwedczuk.javaaudio.domain.pitch;

/**
 * A pitch estimate at a point in time.
 *
 * @param timeSeconds time of the end of the analysis window, in seconds of recorded audio
 *                    since the start of the stream (not wall clock: deterministic and testable)
 */
public record PitchSample(double timeSeconds, PitchEstimate estimate) { }
