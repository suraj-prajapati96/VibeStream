package com.netflix.watchpartyservice.dto;

public record JoinRoomRequest(String inviteCode, String displayName, String avatar) {}
