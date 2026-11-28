package com.netflix.watchpartyservice.service;

import com.netflix.watchpartyservice.config.PartyProperties;
import com.netflix.watchpartyservice.dto.ControlCommand;
import com.netflix.watchpartyservice.dto.CreateRoomRequest;
import com.netflix.watchpartyservice.dto.EventType;
import com.netflix.watchpartyservice.dto.JoinResponse;
import com.netflix.watchpartyservice.dto.JoinRoomRequest;
import com.netflix.watchpartyservice.dto.RoomEvent;
import com.netflix.watchpartyservice.dto.RoomView;
import com.netflix.watchpartyservice.model.Member;
import com.netflix.watchpartyservice.model.PlaybackState;
import com.netflix.watchpartyservice.model.PlaybackStatus;
import com.netflix.watchpartyservice.model.Room;
import com.netflix.watchpartyservice.repository.RoomRepository;
import com.netflix.watchpartyservice.security.TokenService;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;

/**
 * All room rules live here. Every change to one room runs under a per-room lock, which is
 * correct for a single service instance (see README: scaling out needs a distributed lock).
 */
@Service
public class RoomService implements AutoCloseable {

    private static final System.Logger LOG = System.getLogger(RoomService.class.getName());
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // no 0/O/1/I
    private static final int CODE_LENGTH = 6;
    private static final long MAX_POSITION_MS = 24L * 60 * 60 * 1000;

    private final RoomRepository repo;
    private final MovieClient movies;
    private final RoomBroadcaster out;
    private final TokenService tokens;
    private final PartyProperties props;
    private final RateLimiter limiter;

    private final Map<String, Object> locks = new ConcurrentHashMap<>();
    private final Map<String, Integer> sockets = new ConcurrentHashMap<>(); // open sockets per member
    private final SecureRandom random = new SecureRandom();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "party-cleanup");
        t.setDaemon(true);
        return t;
    });

    public RoomService(RoomRepository repo, MovieClient movies, RoomBroadcaster out,
                       TokenService tokens, PartyProperties props, RateLimiter limiter) {
        this.repo = repo;
        this.movies = movies;
        this.out = out;
        this.tokens = tokens;
        this.props = props;
        this.limiter = limiter;
    }

    // ---------------------------------------------------------------- rooms

    public JoinResponse createRoom(CreateRoomRequest req) {
        String name = cleanName(req.displayName());
        String avatar = cleanAvatar(req.avatar());
        if (req.movieId() == null || req.movieId().isBlank()) throw new PartyException(400, "movieId is required");
        String movieId = req.movieId().trim();
        movies.requireReady(movieId);

        long now = now();
        String roomId = UUID.randomUUID().toString();
        String memberId = UUID.randomUUID().toString();
        String code = reserveCode(roomId);
        Member host = new Member(memberId, name, avatar, now, false, false);
        Room room = new Room(roomId, code, movieId, memberId,
                new PlaybackState(PlaybackStatus.PAUSED, 0, now), List.of(host), now);
        repo.save(room);
        scheduleCleanup(roomId, memberId, props.connectTimeoutSeconds());
        return new JoinResponse(view(room), memberId, tokens.issue(memberId, roomId));
    }

    public JoinResponse joinRoom(JoinRoomRequest req) {
        String code = normalizeCode(req.inviteCode());
        String name = cleanName(req.displayName());
        String avatar = cleanAvatar(req.avatar());
        String roomId = repo.roomIdForCode(code).orElseThrow(() -> new PartyException(404, "Invalid invite code"));
        String memberId = UUID.randomUUID().toString();

        synchronized (lock(roomId)) {
            Room room = repo.find(roomId).orElseThrow(() -> new PartyException(404, "Room not found"));
            if (room.members().size() >= props.maxMembers()) {
                throw new PartyException(409, "This room is full (" + props.maxMembers() + " seats)");
            }
            List<Member> members = new ArrayList<>(room.members());
            members.add(new Member(memberId, name, avatar, now(), false, false));
            Room updated = room.withMembers(members);
            repo.save(updated);
            broadcastMembers(updated);
            broadcastSystem(roomId, name + " took a seat");
            scheduleCleanup(roomId, memberId, props.connectTimeoutSeconds());
            return new JoinResponse(view(updated), memberId, tokens.issue(memberId, roomId));
        }
    }

    public RoomView get(String roomId, String memberId) {
        return view(requireMember(roomId, memberId));
    }

    public Room requireMember(String roomId, String memberId) {
        Room room = repo.find(roomId).orElseThrow(() -> new PartyException(404, "Room not found"));
        if (room.member(memberId).isEmpty()) throw new PartyException(403, "You are not in this room");
        return room;
    }

    public void leave(String roomId, String memberId) {
        removeMember(roomId, memberId, "left the room");
    }

    public void kick(String roomId, String hostId, String targetId) {
        synchronized (lock(roomId)) {
            Room room = requireMember(roomId, hostId);
            requireHost(room, hostId, "remove members");
            if (hostId.equals(targetId)) throw new PartyException(400, "The host cannot remove themselves; close the room instead");
            if (room.member(targetId).isEmpty()) throw new PartyException(404, "Member not found");
            out.toRoom(roomId, RoomEvent.of(EventType.KICKED, Map.of("memberId", targetId)));
            removeMember(roomId, targetId, "was removed by the host");
        }
    }

    public void closeRoom(String roomId, String hostId) {
        synchronized (lock(roomId)) {
            Room room = requireMember(roomId, hostId);
            requireHost(room, hostId, "close the room");
            out.toRoom(roomId, RoomEvent.of(EventType.ROOM_CLOSED, Map.of("reason", "The host closed the room")));
            deleteRoomData(room);
        }
    }

    // ------------------------------------------------------------- playback

    /** Host-only play / pause / seek. Anyone else gets 403. */
    public PlaybackState applyControl(String roomId, String memberId, ControlCommand cmd) {
        if (cmd == null || cmd.action() == null) throw new PartyException(400, "action is required");
        Long position = cmd.positionMs();
        if (position != null && (position < 0 || position > MAX_POSITION_MS)) {
            throw new PartyException(400, "positionMs is out of range");
        }
        synchronized (lock(roomId)) {
            Room room = requireMember(roomId, memberId);
            requireHost(room, memberId, "control playback");
            long now = now();
            PlaybackState current = room.playback();
            long delay = cmd.delayMs() == null ? 0 : Math.max(0, Math.min(cmd.delayMs(), props.maxPlayDelayMs()));

            PlaybackState next = switch (cmd.action()) {
                case PLAY -> new PlaybackState(PlaybackStatus.PLAYING,
                        position != null ? position : current.effectivePosition(now), now + delay);
                case PAUSE -> new PlaybackState(PlaybackStatus.PAUSED,
                        position != null ? position : current.effectivePosition(now), now);
                case SEEK -> {
                    if (position == null) throw new PartyException(400, "positionMs is required for SEEK");
                    yield new PlaybackState(current.status(), position, now);
                }
            };
            repo.save(room.withPlayback(next));
            out.toRoom(roomId, RoomEvent.of(EventType.STATE, next));
            return next;
        }
    }

    public void setReady(String roomId, String memberId, boolean ready) {
        updateMember(roomId, memberId, m -> m.withReady(ready));
    }

    // -------------------------------------------------------------- presence

    public void onSocketConnected(String roomId, String memberId) {
        sockets.merge(memberId, 1, Integer::sum);
        updateMember(roomId, memberId, m -> m.withConnected(true));
    }

    public void onSocketClosed(String roomId, String memberId) {
        Integer left = sockets.merge(memberId, -1, Integer::sum);
        if (left != null && left > 0) return; // another tab is still connected
        sockets.remove(memberId);
        updateMember(roomId, memberId, m -> m.withConnected(false));
        scheduleCleanup(roomId, memberId, props.disconnectGraceSeconds());
    }

    // -------------------------------------------------------------- internals

    private void removeMember(String roomId, String memberId, String verb) {
        synchronized (lock(roomId)) {
            Room room = repo.find(roomId).orElse(null);
            if (room == null) return;
            Member leaving = room.member(memberId).orElse(null);
            if (leaving == null) return;

            limiter.forget(memberId);
            sockets.remove(memberId);
            List<Member> rest = room.members().stream().filter(m -> !m.id().equals(memberId)).toList();
            if (rest.isEmpty()) {
                deleteRoomData(room);
                return;
            }
            Room updated = room.withMembers(rest);
            String note = leaving.name() + " " + verb;
            if (room.isHost(memberId)) {
                // longest-present connected member first; if nobody is connected, the longest-present one
                Member next = rest.stream().filter(Member::connected).findFirst().orElse(rest.get(0));
                updated = updated.withHost(next.id());
                note += ". " + next.name() + " is now the host";
            }
            repo.save(updated);
            broadcastMembers(updated);
            broadcastSystem(roomId, note);
        }
    }

    private void updateMember(String roomId, String memberId, UnaryOperator<Member> change) {
        synchronized (lock(roomId)) {
            Room room = repo.find(roomId).orElse(null);
            if (room == null) return;
            Member before = room.member(memberId).orElse(null);
            if (before == null) return;
            Member after = change.apply(before);
            if (after.equals(before)) return;
            List<Member> members = room.members().stream().map(m -> m.id().equals(memberId) ? after : m).toList();
            Room updated = room.withMembers(members);
            repo.save(updated);
            broadcastMembers(updated);
        }
    }

    private void scheduleCleanup(String roomId, String memberId, int afterSeconds) {
        scheduler.schedule(() -> {
            try {
                synchronized (lock(roomId)) {
                    Room room = repo.find(roomId).orElse(null);
                    if (room == null) return;
                    Member member = room.member(memberId).orElse(null);
                    if (member != null && !member.connected()) removeMember(roomId, memberId, "left the room");
                }
            } catch (RuntimeException e) {
                LOG.log(System.Logger.Level.WARNING, "Cleanup failed for room " + roomId, e);
            }
        }, afterSeconds, TimeUnit.SECONDS);
    }

    private void deleteRoomData(Room room) {
        repo.delete(room);
        room.members().forEach(m -> {
            limiter.forget(m.id());
            sockets.remove(m.id());
        });
        locks.remove(room.roomId());
    }

    private void requireHost(Room room, String memberId, String what) {
        if (!room.isHost(memberId)) throw new PartyException(403, "Only the host can " + what);
    }

    private String reserveCode(String roomId) {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder(CODE_LENGTH);
            for (int i = 0; i < CODE_LENGTH; i++) sb.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
            if (repo.reserveCode(sb.toString(), roomId)) return sb.toString();
        }
        throw new PartyException(500, "Could not allocate an invite code, please try again");
    }

    private void broadcastMembers(Room room) {
        out.toRoom(room.roomId(), RoomEvent.of(EventType.MEMBERS, view(room)));
    }

    void broadcastSystem(String roomId, String text) {
        out.toRoom(roomId, RoomEvent.of(EventType.SYSTEM, Map.of("text", text)));
    }

    private RoomView view(Room room) { return RoomView.of(room, props.maxMembers(), now()); }

    private Object lock(String roomId) { return locks.computeIfAbsent(roomId, k -> new Object()); }

    private static long now() { return System.currentTimeMillis(); }

    private static String normalizeCode(String code) {
        String c = code == null ? "" : code.strip().toUpperCase(Locale.ROOT);
        if (c.isEmpty()) throw new PartyException(400, "inviteCode is required");
        return c;
    }

    private static String cleanName(String raw) {
        String name = raw == null ? "" : raw.replaceAll("\\p{Cntrl}", " ").strip();
        if (name.isEmpty() || name.length() > 24) throw new PartyException(400, "Display name must be 1 to 24 characters");
        return name;
    }

    private static String cleanAvatar(String raw) {
        String avatar = raw == null ? "" : raw.strip();
        if (avatar.isEmpty()) return "avatar-1";
        if (!avatar.matches("[A-Za-z0-9_-]{1,32}")) throw new PartyException(400, "Invalid avatar id");
        return avatar;
    }

    @Override
    public void close() {
        scheduler.shutdownNow();
    }
}
