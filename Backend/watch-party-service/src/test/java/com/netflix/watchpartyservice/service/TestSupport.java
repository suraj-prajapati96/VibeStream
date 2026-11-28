package com.netflix.watchpartyservice.service;

import com.netflix.watchpartyservice.config.PartyProperties;
import com.netflix.watchpartyservice.dto.RoomEvent;
import com.netflix.watchpartyservice.model.ChatMessage;
import com.netflix.watchpartyservice.model.Room;
import com.netflix.watchpartyservice.repository.RoomRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** In-memory stand-ins so the room rules can be tested without Redis, Kafka or HTTP. */
final class TestSupport {

    static PartyProperties props() {
        return new PartyProperties(5, 6, 15, 60, 100, 500, 10_000,
                "http://localhost:8081", "0123456789abcdef0123456789abcdef", List.of());
    }

    static class InMemoryRepo implements RoomRepository {
        final Map<String, Room> rooms = new HashMap<>();
        final Map<String, String> codes = new HashMap<>();
        final Map<String, List<ChatMessage>> chats = new HashMap<>();

        public void save(Room room) { rooms.put(room.roomId(), room); }
        public Optional<Room> find(String roomId) { return Optional.ofNullable(rooms.get(roomId)); }
        public boolean reserveCode(String code, String roomId) { return codes.putIfAbsent(code, roomId) == null; }
        public Optional<String> roomIdForCode(String code) { return Optional.ofNullable(codes.get(code)); }
        public void delete(Room room) { rooms.remove(room.roomId()); codes.remove(room.inviteCode()); chats.remove(room.roomId()); }
        public void appendChat(String roomId, ChatMessage m, int keepLast) {
            List<ChatMessage> list = chats.computeIfAbsent(roomId, k -> new ArrayList<>());
            list.add(m);
            while (list.size() > keepLast) list.remove(0);
        }
        public List<ChatMessage> chat(String roomId) { return List.copyOf(chats.getOrDefault(roomId, List.of())); }
    }

    static class RecordingBroadcaster implements RoomBroadcaster {
        final List<RoomEvent> events = new ArrayList<>();
        public void toRoom(String roomId, RoomEvent event) { events.add(event); }
        boolean saw(String type) { return events.stream().anyMatch(e -> e.type().equals(type)); }
    }

    /** Accepts every movie except the id "not-ready". */
    static final MovieClient MOVIES = id -> {
        if ("not-ready".equals(id)) throw new PartyException(409, "This movie is not ready to stream yet");
    };

    private TestSupport() {}
}
