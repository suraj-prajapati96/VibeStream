package com.netflix.watchpartyservice.dto;

public final class EventType {
    public static final String STATE = "STATE";             // data: PlaybackState
    public static final String MEMBERS = "MEMBERS";         // data: RoomView
    public static final String CHAT = "CHAT";               // data: ChatMessage
    public static final String REACTION = "REACTION";       // data: {memberId, name, emoji}
    public static final String SYSTEM = "SYSTEM";           // data: {text}
    public static final String KICKED = "KICKED";           // data: {memberId}
    public static final String ROOM_CLOSED = "ROOM_CLOSED"; // data: {reason}

    private EventType() {}
}
