package com.netflix.watchpartyservice.security;

import com.netflix.watchpartyservice.config.PartyProperties;
import com.netflix.watchpartyservice.service.PartyException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TokenServiceTest {

    private static PartyProperties props(int ttlHours, String secret) {
        return new PartyProperties(5, ttlHours, 15, 60, 100, 500, 10_000, "http://x", secret, List.of());
    }

    private final TokenService tokens = new TokenService(props(6, "0123456789abcdef0123456789abcdef"));

    @Test
    void issuedTokenVerifiesAndCarriesMemberAndRoom() {
        TokenClaims c = tokens.verify(tokens.issue("m1", "r1")).orElseThrow();
        assertEquals("m1", c.memberId());
        assertEquals("r1", c.roomId());
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = tokens.issue("m1", "r1");
        assertFalse(tokens.verify(token + "x").isPresent());
        assertFalse(tokens.verify("garbage").isPresent());
        assertFalse(tokens.verify(null).isPresent());
        String forged = tokens.issue("m1", "r1").split("\\.")[0] + "." + tokens.issue("m2", "r1").split("\\.")[1];
        assertFalse(tokens.verify(forged).isPresent());
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        TokenService other = new TokenService(props(6, "ffffffffffffffffffffffffffffffff"));
        assertFalse(tokens.verify(other.issue("m1", "r1")).isPresent());
    }

    @Test
    void expiredTokenIsRejected() {
        TokenService instant = new TokenService(props(0, "0123456789abcdef0123456789abcdef"));
        assertFalse(instant.verify(instant.issue("m1", "r1")).isPresent());
    }

    @Test
    void bearerHeaderIsParsedAndMissingHeaderIs401() {
        String token = tokens.issue("m1", "r1");
        assertEquals("m1", tokens.fromBearer("Bearer " + token).memberId());
        assertEquals(401, assertThrows(PartyException.class, () -> tokens.fromBearer(null)).status());
        assertEquals(401, assertThrows(PartyException.class, () -> tokens.fromBearer("Bearer nope")).status());
    }

    @Test
    void shortSecretFailsFast() {
        assertThrows(IllegalStateException.class, () -> new TokenService(props(6, "too-short")));
        assertTrue(true);
    }
}
