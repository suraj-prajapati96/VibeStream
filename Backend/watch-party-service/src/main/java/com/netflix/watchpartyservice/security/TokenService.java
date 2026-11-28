package com.netflix.watchpartyservice.security;

import com.netflix.watchpartyservice.config.PartyProperties;
import com.netflix.watchpartyservice.service.PartyException;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

/**
 * Issues and verifies guest room tokens: base64url(memberId:roomId:expiry) "." base64url(HMAC-SHA256).
 * A token proves "this guest joined this room"; it is not a user login.
 */
@Component
public class TokenService {

    private static final String HMAC = "HmacSHA256";
    private static final Base64.Encoder ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DEC = Base64.getUrlDecoder();

    private final byte[] secret;
    private final long ttlSeconds;

    public TokenService(PartyProperties props) {
        String s = props.tokenSecret();
        if (s == null || s.length() < 32) {
            throw new IllegalStateException("party.token-secret must be at least 32 characters (set PARTY_TOKEN_SECRET)");
        }
        this.secret = s.getBytes(StandardCharsets.UTF_8);
        this.ttlSeconds = props.roomTtlHours() * 3600L;
    }

    public String issue(String memberId, String roomId) {
        String payload = memberId + ":" + roomId + ":" + (Instant.now().getEpochSecond() + ttlSeconds);
        return ENC.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + "." + ENC.encodeToString(sign(payload));
    }

    public Optional<TokenClaims> verify(String token) {
        try {
            if (token == null) return Optional.empty();
            String[] parts = token.split("\\.");
            if (parts.length != 2) return Optional.empty();
            String payload = new String(DEC.decode(parts[0]), StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(sign(payload), DEC.decode(parts[1]))) return Optional.empty();
            String[] f = payload.split(":");
            if (f.length != 3) return Optional.empty();
            long exp = Long.parseLong(f[2]);
            if (exp <= Instant.now().getEpochSecond()) return Optional.empty();
            return Optional.of(new TokenClaims(f[0], f[1], exp));
        } catch (IllegalArgumentException e) { // bad base64 or number
            return Optional.empty();
        }
    }

    /** Parses "Bearer <token>" and throws 401 if it is missing or invalid. */
    public TokenClaims fromBearer(String header) {
        if (header == null || !header.startsWith("Bearer ")) {
            throw new PartyException(401, "Missing room token");
        }
        return verify(header.substring(7).trim()).orElseThrow(() -> new PartyException(401, "Invalid or expired room token"));
    }

    private byte[] sign(String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(secret, HMAC));
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
