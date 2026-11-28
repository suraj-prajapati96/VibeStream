# watch-party-service (VibeStream, service #5, port 8085)

Rooms where up to 5 people watch the same movie in sync, with live chat and emoji reactions.
Only the host controls playback. Video itself is still streamed by streaming-service; this
service only synchronises state (play/pause/position), members, chat and reactions.

## Run
    docker compose up -d                       # Redis must be running (shared with streaming-service)
    export PARTY_TOKEN_SECRET="<32+ random characters>"   # required, no default on purpose
    ./mvnw spring-boot:run                     # copy mvnw/.mvn from another service, or use `mvn`
Needs content-service on :8081 (to check a movie is READY). Kafka is not used by this service.

## REST  (/api/v1/rooms)
| Call | Auth | Result |
|---|---|---|
| POST /  {movieId, displayName, avatar?} | none | 201 {room, memberId, token}; caller is host |
| POST /join  {inviteCode, displayName, avatar?} | none | {room, memberId, token}; 409 if full (5) |
| GET /{roomId} | Bearer | room snapshot (late joiners start from `playback`) |
| GET /{roomId}/chat | Bearer | last 100 messages |
| POST /{roomId}/leave | Bearer | 204 |
| DELETE /{roomId} | Bearer, host | 204, closes room |
| DELETE /{roomId}/members/{memberId} | Bearer, host | 204, kicks |
Send the token as `Authorization: Bearer <token>`. Errors: `{status, error}`.

## WebSocket (STOMP at /ws)
CONNECT with native header `Authorization: Bearer <token>`.
Subscribe: `/topic/room/{roomId}` (everything), `/user/queue/errors`, `/user/queue/time`.
Send (to `/app/...`):
- `/room/{id}/control` `{action: PLAY|PAUSE|SEEK, positionMs?, delayMs?}` host only; delayMs (max 10 s) = synced countdown
- `/room/{id}/chat` `{text}`   `/room/{id}/reaction` `{emoji}`   `/room/{id}/ready` `{ready}`
- `/time` `{clientSentAt}` -> `/user/queue/time` `{clientSentAt, serverTime}` for clock offset
Events on the topic: `{type, data, serverTime}` with type STATE, MEMBERS, CHAT, REACTION, SYSTEM, KICKED, ROOM_CLOSED.

## Sync rule (client side)
PLAYING: `expected = positionMs + max(0, serverNow - updatedAt)`, where `serverNow = Date.now() + offset`.
`updatedAt` can be in the future (countdown): show the countdown, hold at `positionMs`.
Seek if drift > ~300 ms, otherwise nudge playbackRate to 1.05 / 0.95.

## Rules implemented
Max 5 members. Host leaves/disconnects -> longest-present connected member becomes host (15 s reconnect grace).
A joiner who never opens the socket is dropped after 60 s. Rooms expire after 6 h. Chat: 500 chars, 5 msgs / 5 s,
reactions from an allow-list, 10 / 5 s. Chat text is plain text: render it as text (React does), never as HTML.

## Known limits
- Single instance: per-room locks and socket counts are in memory. Scaling out needs a distributed lock and a relay broker.
- Redis values use Java serialization; a model change invalidates live rooms (they expire anyway).
- After a service restart, `connected` flags in Redis can be stale until members reconnect.
- No user accounts: a token proves "this guest joined this room". Streaming-service does not yet check it.
- Voice notes and live voice are not built (decided: text and emoji only for now).

## Tests
`src/test/java`: 27 unit tests (room rules, host-only control, cap of 5, promotion, kick, chat limits, tokens)
using in-memory doubles, so they need no Redis.
