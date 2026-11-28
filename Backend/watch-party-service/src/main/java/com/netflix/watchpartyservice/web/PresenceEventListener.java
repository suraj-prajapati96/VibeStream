package com.netflix.watchpartyservice.web;

import com.netflix.watchpartyservice.service.RoomService;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.util.Map;

@Component
public class PresenceEventListener {

    private final RoomService rooms;

    public PresenceEventListener(RoomService rooms) {
        this.rooms = rooms;
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        Map<String, Object> session = StompHeaderAccessor.wrap(event.getMessage()).getSessionAttributes();
        if (session == null) return;
        Object roomId = session.get("roomId");
        Object memberId = session.get("memberId");
        if (roomId != null && memberId != null) rooms.onSocketClosed(roomId.toString(), memberId.toString());
    }
}
