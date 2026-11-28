package com.netflix.watchpartyservice.service;

import com.netflix.watchpartyservice.dto.RoomEvent;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

@Component
public class StompRoomBroadcaster implements RoomBroadcaster {

    private final SimpMessagingTemplate template;

    public StompRoomBroadcaster(SimpMessagingTemplate template) {
        this.template = template;
    }

    @Override
    public void toRoom(String roomId, RoomEvent event) {
        template.convertAndSend("/topic/room/" + roomId, event);
    }
}
