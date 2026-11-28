package com.netflix.watchpartyservice.security;

public record TokenClaims(String memberId, String roomId, long expiresAtEpochSec) {}
