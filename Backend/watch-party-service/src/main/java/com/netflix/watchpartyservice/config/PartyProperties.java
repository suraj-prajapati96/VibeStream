package com.netflix.watchpartyservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "party")
public record PartyProperties(
        int maxMembers,
        int roomTtlHours,
        int disconnectGraceSeconds,
        int connectTimeoutSeconds,
        int chatHistorySize,
        int maxChatLength,
        int maxPlayDelayMs,
        String contentServiceUrl,
        String tokenSecret,
        List<String> allowedOrigins) {
}
