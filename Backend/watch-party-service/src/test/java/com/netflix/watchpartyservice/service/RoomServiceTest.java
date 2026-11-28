package com.netflix.watchpartyservice.service;

import com.netflix.watchpartyservice.dto.ControlCommand;
import com.netflix.watchpartyservice.dto.CreateRoomRequest;
import com.netflix.watchpartyservice.dto.EventType;
import com.netflix.watchpartyservice.dto.JoinResponse;
import com.netflix.watchpartyservice.dto.JoinRoomRequest;
import com.netflix.watchpartyservice.model.ControlAction;
import com.netflix.watchpartyservice.model.PlaybackState;
import com.netflix.watchpartyservice.model.PlaybackStatus;
import com.netflix.watchpartyservice.security.TokenService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoomServiceTest {

    private final TestSupport.InMemoryRepo repo = new TestSupport.InMemoryRepo();
    private final TestSupport.RecordingBroadcaster out = new TestSupport.RecordingBroadcaster();
    private final RoomService rooms = new RoomService(repo, TestSupport.MOVIES, out,
            new TokenService(TestSupport.props()), TestSupport.props(), new RateLimiter());

    private JoinResponse host() { return rooms.createRoom(new CreateRoomRequest("movie-1", "Suraj", "avatar-2")); }

    private JoinResponse guest(JoinResponse room, String name) {
        return rooms.joinRoom(new JoinRoomRequest(room.room().inviteCode(), name, null));
    }

    private static int status(Runnable action) {
        return assertThrows(PartyException.class, action::run).status();
    }

    @Test
    void createRoomMakesCreatorTheHostWithPausedPlayback() {
        JoinResponse r = host();
        assertEquals(r.memberId(), r.room().hostId());
        assertEquals(6, r.room().inviteCode().length());
        assertEquals(PlaybackStatus.PAUSED, r.room().playback().status());
        assertEquals(1, r.room().members().size());
    }

    @Test
    void movieThatIsNotReadyCannotGetARoom() {
        assertEquals(409, status(() -> rooms.createRoom(new CreateRoomRequest("not-ready", "A", null))));
    }

    @Test
    void roomHoldsFiveMembersAndRejectsTheSixth() {
        JoinResponse r = host();
        for (int i = 2; i <= 5; i++) guest(r, "Guest" + i);
        assertEquals(5, repo.find(r.room().roomId()).orElseThrow().members().size());
        assertEquals(409, status(() -> guest(r, "TooMany")));
    }

    @Test
    void unknownInviteCodeIs404AndCodeIsCaseInsensitive() {
        assertEquals(404, status(() -> rooms.joinRoom(new JoinRoomRequest("NOPE12", "A", null))));
        JoinResponse r = host();
        JoinResponse g = rooms.joinRoom(new JoinRoomRequest(r.room().inviteCode().toLowerCase(), "Aman", null));
        assertEquals(2, g.room().members().size());
    }

    @Test
    void onlyTheHostCanControlPlayback() {
        JoinResponse r = host();
        JoinResponse g = guest(r, "Aman");
        String roomId = r.room().roomId();
        assertEquals(403, status(() -> rooms.applyControl(roomId, g.memberId(),
                new ControlCommand(ControlAction.PLAY, 0L, null))));
        PlaybackState s = rooms.applyControl(roomId, r.memberId(), new ControlCommand(ControlAction.PLAY, 5_000L, null));
        assertEquals(PlaybackStatus.PLAYING, s.status());
        assertEquals(5_000L, s.positionMs());
        assertTrue(out.saw(EventType.STATE));
    }

    @Test
    void playDelayIsClampedAndSeekNeedsAPosition() {
        JoinResponse r = host();
        String roomId = r.room().roomId();
        long before = System.currentTimeMillis();
        PlaybackState s = rooms.applyControl(roomId, r.memberId(), new ControlCommand(ControlAction.PLAY, 0L, 999_999));
        assertTrue(s.updatedAt() >= before + 10_000L);
        assertTrue(s.updatedAt() <= System.currentTimeMillis() + 10_000L);
        assertEquals(400, status(() -> rooms.applyControl(roomId, r.memberId(), new ControlCommand(ControlAction.SEEK, null, null))));
        assertEquals(400, status(() -> rooms.applyControl(roomId, r.memberId(), new ControlCommand(ControlAction.SEEK, -5L, null))));
    }

    @Test
    void effectivePositionAdvancesOnlyWhilePlayingAndAfterTheStartTime() {
        PlaybackState playing = new PlaybackState(PlaybackStatus.PLAYING, 1_000, 10_000);
        assertEquals(1_000L, playing.effectivePosition(9_000));   // countdown not finished yet
        assertEquals(4_000L, playing.effectivePosition(13_000));
        assertEquals(1_000L, new PlaybackState(PlaybackStatus.PAUSED, 1_000, 10_000).effectivePosition(99_000));
    }

    @Test
    void hostLeavingPromotesTheLongestPresentConnectedMember() {
        JoinResponse r = host();
        JoinResponse a = guest(r, "Aman");
        JoinResponse b = guest(r, "Bhavya");
        String roomId = r.room().roomId();
        rooms.onSocketConnected(roomId, b.memberId()); // only Bhavya is online
        rooms.leave(roomId, r.memberId());
        assertEquals(b.memberId(), repo.find(roomId).orElseThrow().hostId());
        assertEquals(2, repo.find(roomId).orElseThrow().members().size());
        assertEquals(403, status(() -> rooms.applyControl(roomId, a.memberId(), new ControlCommand(ControlAction.PAUSE, null, null))));
    }

    @Test
    void hostLeavingWithNobodyOnlineStillPromotesTheOldestRemaining() {
        JoinResponse r = host();
        JoinResponse a = guest(r, "Aman");
        guest(r, "Bhavya");
        rooms.leave(r.room().roomId(), r.memberId());
        assertEquals(a.memberId(), repo.find(r.room().roomId()).orElseThrow().hostId());
    }

    @Test
    void lastMemberLeavingDeletesTheRoomAndItsInviteCode() {
        JoinResponse r = host();
        rooms.leave(r.room().roomId(), r.memberId());
        assertFalse(repo.find(r.room().roomId()).isPresent());
        assertFalse(repo.roomIdForCode(r.room().inviteCode()).isPresent());
    }

    @Test
    void onlyTheHostCanKickAndTheHostCannotKickThemselves() {
        JoinResponse r = host();
        JoinResponse a = guest(r, "Aman");
        JoinResponse b = guest(r, "Bhavya");
        String roomId = r.room().roomId();
        assertEquals(403, status(() -> rooms.kick(roomId, a.memberId(), b.memberId())));
        assertEquals(400, status(() -> rooms.kick(roomId, r.memberId(), r.memberId())));
        rooms.kick(roomId, r.memberId(), b.memberId());
        assertFalse(repo.find(roomId).orElseThrow().member(b.memberId()).isPresent());
        assertTrue(out.saw(EventType.KICKED));
    }

    @Test
    void closeRoomIsHostOnlyAndRemovesEverything() {
        JoinResponse r = host();
        JoinResponse a = guest(r, "Aman");
        String roomId = r.room().roomId();
        assertEquals(403, status(() -> rooms.closeRoom(roomId, a.memberId())));
        rooms.closeRoom(roomId, r.memberId());
        assertFalse(repo.find(roomId).isPresent());
        assertTrue(out.saw(EventType.ROOM_CLOSED));
    }

    @Test
    void outsidersAreRejectedByRequireMember() {
        JoinResponse r = host();
        assertEquals(403, status(() -> rooms.requireMember(r.room().roomId(), "someone-else")));
        assertEquals(404, status(() -> rooms.requireMember("no-such-room", r.memberId())));
    }

    @Test
    void readyFlagIsStoredPerMember() {
        JoinResponse r = host();
        rooms.setReady(r.room().roomId(), r.memberId(), true);
        assertTrue(repo.find(r.room().roomId()).orElseThrow().member(r.memberId()).orElseThrow().ready());
    }

    @Test
    void invalidDisplayNamesAreRejected() {
        assertEquals(400, status(() -> rooms.createRoom(new CreateRoomRequest("movie-1", "   ", null))));
        assertEquals(400, status(() -> rooms.createRoom(new CreateRoomRequest("movie-1", "x".repeat(25), null))));
    }
}
