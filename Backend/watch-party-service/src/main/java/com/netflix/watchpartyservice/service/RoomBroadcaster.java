package com.netflix.watchpartyservice.service;

import com.netflix.watchpartyservice.dto.RoomEvent;

/** Sends an event to every subscriber of a room. Kept as an interface so a multi-instance relay can replace it. */
public interface RoomBroadcaster {
    void toRoom(String roomId, RoomEvent event);
}
