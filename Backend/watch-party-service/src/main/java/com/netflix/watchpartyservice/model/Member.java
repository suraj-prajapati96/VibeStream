package com.netflix.watchpartyservice.model;

import java.io.Serializable;

public record Member(String id, String name, String avatar, long joinedAt, boolean ready, boolean connected)
        implements Serializable {

    public Member withReady(boolean value) { return new Member(id, name, avatar, joinedAt, value, connected); }

    public Member withConnected(boolean value) { return new Member(id, name, avatar, joinedAt, ready, value); }
}
