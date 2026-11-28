package com.netflix.watchpartyservice.model;

import java.io.Serializable;

public record ChatMessage(String id, String memberId, String name, String avatar, String text, long sentAt)
        implements Serializable {
}
