package com.netflix.watchpartyservice.dto;

/** token must be sent as "Authorization: Bearer ..." on REST calls and on the STOMP CONNECT frame. */
public record JoinResponse(RoomView room, String memberId, String token) {}
