package com.netflix.watchpartyservice.dto;

import com.netflix.watchpartyservice.model.ControlAction;

/** positionMs: host's real player position (required for SEEK). delayMs: optional start countdown for PLAY. */
public record ControlCommand(ControlAction action, Long positionMs, Integer delayMs) {}
