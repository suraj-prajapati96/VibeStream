package com.netflix.watchpartyservice.security;

import java.security.Principal;

/** The authenticated socket user; its name is the memberId, which is what @SendToUser routes by. */
public record StompPrincipal(String name) implements Principal {
    @Override
    public String getName() { return name; }
}
