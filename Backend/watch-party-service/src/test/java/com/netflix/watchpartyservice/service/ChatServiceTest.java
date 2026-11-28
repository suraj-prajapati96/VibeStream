package com.netflix.watchpartyservice.service;

import com.netflix.watchpartyservice.dto.CreateRoomRequest;
import com.netflix.watchpartyservice.dto.EventType;
import com.netflix.watchpartyservice.dto.JoinResponse;
import com.netflix.watchpartyservice.model.ChatMessage;
import com.netflix.watchpartyservice.security.TokenService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatServiceTest {

    private final TestSupport.InMemoryRepo repo = new TestSupport.InMemoryRepo();
    private final TestSupport.RecordingBroadcaster out = new TestSupport.RecordingBroadcaster();
    private final RateLimiter limiter = new RateLimiter();
    private final RoomService rooms = new RoomService(repo, TestSupport.MOVIES, out,
            new TokenService(TestSupport.props()), TestSupport.props(), limiter);
    private final ChatService chat = new ChatService(rooms, repo, out, limiter, TestSupport.props());

    private JoinResponse host() { return rooms.createRoom(new CreateRoomRequest("movie-1", "Suraj", null)); }

    private static int status(Runnable action) {
        return assertThrows(PartyException.class, action::run).status();
    }

    @Test
    void messageIsStoredBroadcastAndCleaned() {
        JoinResponse r = host();
        ChatMessage m = chat.sendChat(r.room().roomId(), r.memberId(), "  hello\u0007 team  ");
        assertEquals("hello  team", m.text());
        assertEquals("Suraj", m.name());
        assertTrue(out.saw(EventType.CHAT));
        assertEquals(1, chat.history(r.room().roomId(), r.memberId()).size());
    }

    @Test
    void emptyAndTooLongMessagesAreRejected() {
        JoinResponse r = host();
        String roomId = r.room().roomId();
        assertEquals(400, status(() -> chat.sendChat(roomId, r.memberId(), "   ")));
        assertEquals(400, status(() -> chat.sendChat(roomId, r.memberId(), "x".repeat(501))));
    }

    @Test
    void sixthMessageInAShortWindowIsRateLimited() {
        JoinResponse r = host();
        String roomId = r.room().roomId();
        for (int i = 0; i < 5; i++) chat.sendChat(roomId, r.memberId(), "msg " + i);
        assertEquals(429, status(() -> chat.sendChat(roomId, r.memberId(), "one too many")));
    }

    @Test
    void historyKeepsOnlyTheLastHundred() {
        JoinResponse r = host();
        String roomId = r.room().roomId();
        for (int i = 0; i < 120; i++) {
            repo.appendChat(roomId, new ChatMessage("id" + i, r.memberId(), "Suraj", "a", "m" + i, i), 100);
        }
        assertEquals(100, chat.history(roomId, r.memberId()).size());
        assertEquals("m20", chat.history(roomId, r.memberId()).get(0).text());
    }

    @Test
    void onlyAllowListedEmojisPassAndReactionsAreNotStored() {
        JoinResponse r = host();
        String roomId = r.room().roomId();
        chat.sendReaction(roomId, r.memberId(), "🍿");
        assertTrue(out.saw(EventType.REACTION));
        assertEquals(400, status(() -> chat.sendReaction(roomId, r.memberId(), "<script>")));
        assertTrue(chat.history(roomId, r.memberId()).isEmpty());
    }

    @Test
    void nonMembersCannotChat() {
        JoinResponse r = host();
        assertEquals(403, status(() -> chat.sendChat(r.room().roomId(), "stranger", "hi")));
        assertFalse(out.saw(EventType.CHAT));
    }
}
