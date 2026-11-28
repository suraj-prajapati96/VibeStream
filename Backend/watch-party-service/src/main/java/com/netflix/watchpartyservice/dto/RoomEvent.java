package com.netflix.watchpartyservice.dto;

/** Envelope for everything broadcast on /topic/room/{roomId}. See EventType for the values of type. */
public record RoomEvent(String type, Object data, long serverTime) {

    public static RoomEvent of(String type, Object data) {
        return new RoomEvent(type, data, System.currentTimeMillis());
    }
}
