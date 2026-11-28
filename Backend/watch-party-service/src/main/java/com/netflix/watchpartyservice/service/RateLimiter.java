package com.netflix.watchpartyservice.service;

import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Sliding-window limiter, in memory (single instance). */
@Component
public class RateLimiter {

    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    public boolean tryAcquire(String key, int max, long windowMs, long now) {
        Deque<Long> window = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && now - window.peekFirst() >= windowMs) window.pollFirst();
            if (window.size() >= max) return false;
            window.addLast(now);
            return true;
        }
    }

    public void forget(String keyPrefixOwner) {
        hits.remove("chat:" + keyPrefixOwner);
        hits.remove("react:" + keyPrefixOwner);
    }
}
