package com.netflix.watchpartyservice.service;

/** A rule violation that should reach the client as an HTTP status (REST) or an error message (STOMP). */
public class PartyException extends RuntimeException {
    private final int status;

    public PartyException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int status() { return status; }
}
