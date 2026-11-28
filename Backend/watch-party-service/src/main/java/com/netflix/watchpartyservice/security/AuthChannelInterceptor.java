package com.netflix.watchpartyservice.security;

import com.netflix.watchpartyservice.service.PartyException;
import com.netflix.watchpartyservice.service.RoomService;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gatekeeper for every inbound STOMP frame.
 *  CONNECT   : needs a valid room token and an existing membership.
 *  SUBSCRIBE : only the caller's own room topic and the caller's private queues.
 *  SEND      : only /app/... destinations of the caller's own room (a client must never be
 *              able to publish straight to /topic, which would bypass all host checks).
 */
@Component
public class AuthChannelInterceptor implements ChannelInterceptor {

    static final String ROOM_ATTR = "roomId";
    static final String MEMBER_ATTR = "memberId";

    private static final Pattern TOPIC = Pattern.compile("^/topic/room/([^/]+)$");
    private static final Pattern APP = Pattern.compile("^/app/room/([^/]+)/[a-z-]+$");

    private final TokenService tokens;
    private final RoomService rooms;

    // @Lazy breaks the cycle: broker config -> this interceptor -> RoomService -> SimpMessagingTemplate -> broker config
    public AuthChannelInterceptor(TokenService tokens, @Lazy RoomService rooms) {
        this.tokens = tokens;
        this.rooms = rooms;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) return message;
        StompCommand command = accessor.getCommand();
        try {
            if (StompCommand.CONNECT.equals(command)) {
                connect(accessor);
            } else if (StompCommand.SUBSCRIBE.equals(command)) {
                authorizeSubscribe(accessor);
            } else if (StompCommand.SEND.equals(command)) {
                authorizeSend(accessor);
            }
        } catch (PartyException e) {
            throw new MessageDeliveryException(message, e.getMessage());
        }
        return message;
    }

    private void connect(StompHeaderAccessor accessor) {
        TokenClaims claims = tokens.fromBearer(accessor.getFirstNativeHeader("Authorization"));
        rooms.requireMember(claims.roomId(), claims.memberId());
        accessor.setUser(new StompPrincipal(claims.memberId()));
        Map<String, Object> session = accessor.getSessionAttributes();
        if (session == null) throw new PartyException(500, "No session attributes");
        session.put(ROOM_ATTR, claims.roomId());
        session.put(MEMBER_ATTR, claims.memberId());
        rooms.onSocketConnected(claims.roomId(), claims.memberId());
    }

    private void authorizeSubscribe(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        String roomId = sessionRoom(accessor);
        if (destination == null) throw new PartyException(403, "Missing destination");
        if (destination.startsWith("/user/queue/")) return;
        Matcher m = TOPIC.matcher(destination);
        if (!m.matches() || !m.group(1).equals(roomId)) throw new PartyException(403, "Subscription not allowed");
    }

    private void authorizeSend(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        String roomId = sessionRoom(accessor);
        if ("/app/time".equals(destination)) return;
        Matcher m = destination == null ? null : APP.matcher(destination);
        if (m == null || !m.matches() || !m.group(1).equals(roomId)) throw new PartyException(403, "Destination not allowed");
    }

    private String sessionRoom(StompHeaderAccessor accessor) {
        Map<String, Object> session = accessor.getSessionAttributes();
        Object roomId = session == null ? null : session.get(ROOM_ATTR);
        if (roomId == null) throw new PartyException(401, "Not authenticated");
        return roomId.toString();
    }
}
