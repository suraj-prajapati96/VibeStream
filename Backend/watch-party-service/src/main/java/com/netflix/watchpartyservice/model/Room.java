package com.netflix.watchpartyservice.model;

import java.io.Serializable;
import java.util.List;
import java.util.Optional;

/** Immutable snapshot of a room; members are kept in join order. */
public record Room(String roomId, String inviteCode, String movieId, String hostId,
                   PlaybackState playback, List<Member> members, long createdAt) implements Serializable {

    public Room {
        members = List.copyOf(members);
    }

    public Optional<Member> member(String memberId) {
        return members.stream().filter(m -> m.id().equals(memberId)).findFirst();
    }

    public boolean isHost(String memberId) { return hostId.equals(memberId); }

    public Room withMembers(List<Member> value) { return new Room(roomId, inviteCode, movieId, hostId, playback, value, createdAt); }

    public Room withHost(String value) { return new Room(roomId, inviteCode, movieId, value, playback, members, createdAt); }

    public Room withPlayback(PlaybackState value) { return new Room(roomId, inviteCode, movieId, hostId, value, members, createdAt); }
}
