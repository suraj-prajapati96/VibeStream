package com.netflix.watchpartyservice.web;

import com.netflix.watchpartyservice.dto.CreateRoomRequest;
import com.netflix.watchpartyservice.dto.JoinResponse;
import com.netflix.watchpartyservice.dto.JoinRoomRequest;
import com.netflix.watchpartyservice.dto.RoomView;
import com.netflix.watchpartyservice.model.ChatMessage;
import com.netflix.watchpartyservice.security.TokenClaims;
import com.netflix.watchpartyservice.security.TokenService;
import com.netflix.watchpartyservice.service.ChatService;
import com.netflix.watchpartyservice.service.PartyException;
import com.netflix.watchpartyservice.service.RoomService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/rooms")
public class RoomController {

    private final RoomService rooms;
    private final ChatService chat;
    private final TokenService tokens;

    public RoomController(RoomService rooms, ChatService chat, TokenService tokens) {
        this.rooms = rooms;
        this.chat = chat;
        this.tokens = tokens;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JoinResponse create(@RequestBody CreateRoomRequest request) {
        return rooms.createRoom(request);
    }

    @PostMapping("/join")
    public JoinResponse join(@RequestBody JoinRoomRequest request) {
        return rooms.joinRoom(request);
    }

    @GetMapping("/{roomId}")
    public RoomView get(@PathVariable("roomId") String roomId,
                        @RequestHeader(value = "Authorization", required = false) String auth) {
        return rooms.get(roomId, claims(auth, roomId).memberId());
    }

    @GetMapping("/{roomId}/chat")
    public List<ChatMessage> history(@PathVariable("roomId") String roomId,
                                     @RequestHeader(value = "Authorization", required = false) String auth) {
        return chat.history(roomId, claims(auth, roomId).memberId());
    }

    @PostMapping("/{roomId}/leave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@PathVariable("roomId") String roomId,
                      @RequestHeader(value = "Authorization", required = false) String auth) {
        rooms.leave(roomId, claims(auth, roomId).memberId());
    }

    @DeleteMapping("/{roomId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void close(@PathVariable("roomId") String roomId,
                      @RequestHeader(value = "Authorization", required = false) String auth) {
        rooms.closeRoom(roomId, claims(auth, roomId).memberId());
    }

    @DeleteMapping("/{roomId}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void kick(@PathVariable("roomId") String roomId, @PathVariable("memberId") String memberId,
                     @RequestHeader(value = "Authorization", required = false) String auth) {
        rooms.kick(roomId, claims(auth, roomId).memberId(), memberId);
    }

    /** The token must be valid and issued for exactly this room. */
    private TokenClaims claims(String auth, String roomId) {
        TokenClaims claims = tokens.fromBearer(auth);
        if (!claims.roomId().equals(roomId)) throw new PartyException(403, "Token is for a different room");
        return claims;
    }
}
