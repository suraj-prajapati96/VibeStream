package com.netflix.watchpartyservice.repository;

import com.netflix.watchpartyservice.model.ChatMessage;
import com.netflix.watchpartyservice.model.Room;

import java.util.List;
import java.util.Optional;

public interface RoomRepository {
    /** Stores the room and refreshes the expiry of everything that belongs to it. */
    void save(Room room);

    Optional<Room> find(String roomId);

    /** Atomically claims an invite code; false if it is already taken. */
    boolean reserveCode(String code, String roomId);

    Optional<String> roomIdForCode(String code);

    /** Removes the room, its invite code and its chat history. */
    void delete(Room room);

    void appendChat(String roomId, ChatMessage message, int keepLast);

    List<ChatMessage> chat(String roomId);
}
