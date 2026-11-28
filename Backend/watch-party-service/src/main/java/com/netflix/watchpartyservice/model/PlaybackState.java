package com.netflix.watchpartyservice.model;

import java.io.Serializable;

/**
 * Authoritative playback state. Clients derive the current position as
 * positionMs + max(0, now - updatedAt) while PLAYING. updatedAt may lie in the
 * future (a synchronized countdown): until then the position stays at positionMs.
 */
public record PlaybackState(PlaybackStatus status, long positionMs, long updatedAt) implements Serializable {

    public long effectivePosition(long now) {
        return status == PlaybackStatus.PLAYING ? positionMs + Math.max(0, now - updatedAt) : positionMs;
    }
}
