package com.netflix.watchpartyservice.service;

public interface MovieClient {
    /** Throws PartyException (404 / 409 / 502) unless the movie exists and is READY to stream. */
    void requireReady(String movieId);
}
