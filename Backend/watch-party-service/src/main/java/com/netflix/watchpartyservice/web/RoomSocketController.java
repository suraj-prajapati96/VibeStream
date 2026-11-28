package com.netflix.watchpartyservice.web;

import com.netflix.watchpartyservice.dto.ChatInput;
import com.netflix.watchpartyservice.dto.ControlCommand;
import com.netflix.watchpartyservice.dto.ErrorMessage;
import com.netflix.watchpartyservice.dto.ReactionInput;
import com.netflix.watchpartyservice.dto.ReadyInput;
import com.netflix.watchpartyservice.dto.TimeRequest;
import com.netflix.watchpartyservice.dto.TimeResponse;
import com.netflix.watchpartyservice.service.ChatService;
import com.netflix.watchpartyservice.service.PartyException;
import com.netflix.watchpartyservice.service.RoomService;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

import java.security.Principal;

/**
 * STOMP entry points. The memberId always comes from the authenticated Principal, never from the payload.
 * Results are broadcast by the services; errors go only to the sender on /user/queue/errors.
 */
@Controller
public class RoomSocketController {

    private static final System.Logger LOG = System.getLogger(RoomSocketController.class.getName());

    private final RoomService rooms;
    private final ChatService chat;

    public RoomSocketController(RoomService rooms, ChatService chat) {
        this.rooms = rooms;
        this.chat = chat;
    }

    @MessageMapping("/room/{roomId}/control")
    public void control(@DestinationVariable("roomId") String roomId, @Payload ControlCommand command, Principal user) {
        rooms.applyControl(roomId, user.getName(), command);
    }

    @MessageMapping("/room/{roomId}/chat")
    public void chat(@DestinationVariable("roomId") String roomId, @Payload ChatInput input, Principal user) {
        chat.sendChat(roomId, user.getName(), input == null ? null : input.text());
    }

    @MessageMapping("/room/{roomId}/reaction")
    public void reaction(@DestinationVariable("roomId") String roomId, @Payload ReactionInput input, Principal user) {
        chat.sendReaction(roomId, user.getName(), input == null ? null : input.emoji());
    }

    @MessageMapping("/room/{roomId}/ready")
    public void ready(@DestinationVariable("roomId") String roomId, @Payload ReadyInput input, Principal user) {
        rooms.setReady(roomId, user.getName(), input != null && input.ready());
    }

    /** Clock sync: the client sends its time, gets the server time back on /user/queue/time. */
    @MessageMapping("/time")
    @SendToUser("/queue/time")
    public TimeResponse time(@Payload TimeRequest request) {
        return new TimeResponse(request == null ? 0 : request.clientSentAt(), System.currentTimeMillis());
    }

    @MessageExceptionHandler
    @SendToUser("/queue/errors")
    public ErrorMessage onError(Exception e) {
        if (e instanceof PartyException p) return new ErrorMessage(p.status(), p.getMessage());
        LOG.log(System.Logger.Level.WARNING, "Unexpected STOMP error", e);
        return new ErrorMessage(500, "Something went wrong");
    }
}
