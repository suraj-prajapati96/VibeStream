package com.netflix.watchpartyservice.service;

import com.netflix.watchpartyservice.config.PartyProperties;
import com.netflix.watchpartyservice.dto.EventType;
import com.netflix.watchpartyservice.dto.RoomEvent;
import com.netflix.watchpartyservice.model.ChatMessage;
import com.netflix.watchpartyservice.model.Member;
import com.netflix.watchpartyservice.repository.RoomRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Text chat and emoji reactions. Text is stored as plain text (control characters stripped,
 * length capped): clients must render it as text, never as HTML.
 */
@Service
public class ChatService {

    public static final Set<String> ALLOWED_EMOJIS =
            Set.of("🍿", "😂", "😱", "😍", "👏", "🔥", "😢", "❤️", "👍", "😮");

    private static final int CHAT_MAX = 5, CHAT_WINDOW_MS = 5_000;
    private static final int REACT_MAX = 10, REACT_WINDOW_MS = 5_000;

    private final RoomService rooms;
    private final RoomRepository repo;
    private final RoomBroadcaster out;
    private final RateLimiter limiter;
    private final PartyProperties props;

    public ChatService(RoomService rooms, RoomRepository repo, RoomBroadcaster out,
                       RateLimiter limiter, PartyProperties props) {
        this.rooms = rooms;
        this.repo = repo;
        this.out = out;
        this.limiter = limiter;
        this.props = props;
    }

    public ChatMessage sendChat(String roomId, String memberId, String rawText) {
        Member member = rooms.requireMember(roomId, memberId).member(memberId).orElseThrow();
        String text = rawText == null ? "" : rawText.replaceAll("\\p{Cntrl}", " ").strip();
        if (text.isEmpty()) throw new PartyException(400, "Message is empty");
        if (text.length() > props.maxChatLength()) {
            throw new PartyException(400, "Message is longer than " + props.maxChatLength() + " characters");
        }
        if (!limiter.tryAcquire("chat:" + memberId, CHAT_MAX, CHAT_WINDOW_MS, System.currentTimeMillis())) {
            throw new PartyException(429, "You are sending messages too fast");
        }
        ChatMessage message = new ChatMessage(UUID.randomUUID().toString(), memberId, member.name(),
                member.avatar(), text, System.currentTimeMillis());
        repo.appendChat(roomId, message, props.chatHistorySize());
        out.toRoom(roomId, RoomEvent.of(EventType.CHAT, message));
        return message;
    }

    /** Reactions are ephemeral: broadcast only, never stored. */
    public void sendReaction(String roomId, String memberId, String emoji) {
        Member member = rooms.requireMember(roomId, memberId).member(memberId).orElseThrow();
        if (emoji == null || !ALLOWED_EMOJIS.contains(emoji)) throw new PartyException(400, "Emoji is not allowed");
        if (!limiter.tryAcquire("react:" + memberId, REACT_MAX, REACT_WINDOW_MS, System.currentTimeMillis())) {
            throw new PartyException(429, "Too many reactions");
        }
        out.toRoom(roomId, RoomEvent.of(EventType.REACTION,
                Map.of("memberId", memberId, "name", member.name(), "emoji", emoji)));
    }

    public List<ChatMessage> history(String roomId, String memberId) {
        rooms.requireMember(roomId, memberId);
        return repo.chat(roomId);
    }
}
