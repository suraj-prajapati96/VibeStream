package com.netflix.watchpartyservice.repository;

import com.netflix.watchpartyservice.config.PartyProperties;
import com.netflix.watchpartyservice.model.ChatMessage;
import com.netflix.watchpartyservice.model.Room;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

@Repository
public class RedisRoomRepository implements RoomRepository {

    private final RedisTemplate<String, Object> redis;
    private final PartyProperties props;

    public RedisRoomRepository(RedisTemplate<String, Object> redis, PartyProperties props) {
        this.redis = redis;
        this.props = props;
    }

    private Duration ttl() { return Duration.ofHours(props.roomTtlHours()); }

    private static String roomKey(String roomId) { return "party:room:" + roomId; }
    private static String codeKey(String code) { return "party:code:" + code; }
    private static String chatKey(String roomId) { return "party:chat:" + roomId; }

    @Override
    public void save(Room room) {
        redis.opsForValue().set(roomKey(room.roomId()), room, ttl());
        redis.expire(codeKey(room.inviteCode()), ttl());
        redis.expire(chatKey(room.roomId()), ttl());
    }

    @Override
    public Optional<Room> find(String roomId) {
        Object value = redis.opsForValue().get(roomKey(roomId));
        return value instanceof Room room ? Optional.of(room) : Optional.empty();
    }

    @Override
    public boolean reserveCode(String code, String roomId) {
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(codeKey(code), roomId, ttl()));
    }

    @Override
    public Optional<String> roomIdForCode(String code) {
        Object value = redis.opsForValue().get(codeKey(code));
        return value instanceof String id ? Optional.of(id) : Optional.empty();
    }

    @Override
    public void delete(Room room) {
        redis.delete(List.of(roomKey(room.roomId()), codeKey(room.inviteCode()), chatKey(room.roomId())));
    }

    @Override
    public void appendChat(String roomId, ChatMessage message, int keepLast) {
        String key = chatKey(roomId);
        redis.opsForList().rightPush(key, message);
        redis.opsForList().trim(key, -keepLast, -1);
        redis.expire(key, ttl());
    }

    @Override
    public List<ChatMessage> chat(String roomId) {
        List<Object> raw = redis.opsForList().range(chatKey(roomId), 0, -1);
        if (raw == null) return List.of();
        return raw.stream().filter(ChatMessage.class::isInstance).map(ChatMessage.class::cast).toList();
    }
}
