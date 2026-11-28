package com.netflix.watchpartyservice.dto;

import com.netflix.watchpartyservice.model.Member;
import com.netflix.watchpartyservice.model.PlaybackState;
import com.netflix.watchpartyservice.model.Room;

import java.util.List;

public record RoomView(String roomId, String inviteCode, String movieId, String hostId, int maxMembers,
                       List<Member> members, PlaybackState playback, long serverTime) {

    public static RoomView of(Room room, int maxMembers, long now) {
        return new RoomView(room.roomId(), room.inviteCode(), room.movieId(), room.hostId(), maxMembers,
                room.members(), room.playback(), now);
    }
}
