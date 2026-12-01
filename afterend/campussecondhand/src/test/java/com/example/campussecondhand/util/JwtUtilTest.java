package com.example.campussecondhand.util;

import com.example.campussecondhand.entity.User;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilTest {
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String KEY = key((byte) 1);
    private final JwtUtil jwt = new JwtUtil(KEY, 3600, CLOCK);

    private static String key(byte value) {
        byte[] bytes = new byte[64];
        Arrays.fill(bytes, value);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private User user() {
        User user = new User();
        user.setId(7L);
        user.setUsername("student");
        user.setPassword("test-only-hash");
        user.setEmail("student@example.invalid");
        return user;
    }

    @Test
    void resetAndAccessTokensCannotBeInterchanged() {
        User user = user();
        String access = jwt.generateToken(user);
        String reset = jwt.generatePasswordResetToken(user);
        assertNull(jwt.getUserIdFromToken(reset));
        assertNull(jwt.getUserIdFromPasswordResetToken(access));
        assertFalse(jwt.matchesPasswordResetToken(access, user));
        assertFalse(jwt.hasCurrentCredentials(reset, user));
        assertEquals(7L, jwt.getUserIdFromPasswordResetToken(reset));
        assertTrue(jwt.matchesPasswordResetToken(reset, user));
    }

    @Test
    void resetLinkExpiresAfterFifteenMinutes() {
        String token = jwt.generatePasswordResetToken(user());
        JwtUtil later = new JwtUtil(KEY, 3600, Clock.fixed(NOW.plusSeconds(901), ZoneOffset.UTC));
        assertNull(later.getUserIdFromPasswordResetToken(token));
    }

    @Test
    void passwordOrEmailChangeRevokesAllLinksAndAccessSessions() {
        User user = user();
        String access = jwt.generateToken(user);
        String reset = jwt.generatePasswordResetToken(user);
        String another = jwt.generatePasswordResetToken(user);
        assertNotEquals(reset, another);
        assertTrue(jwt.hasCurrentCredentials(access, user));
        user.setEmail("new@example.invalid");
        assertFalse(jwt.matchesPasswordResetToken(reset, user));
        user.setEmail("student@example.invalid");
        user.setPassword("new-test-only-hash");
        assertFalse(jwt.hasCurrentCredentials(access, user));
        assertFalse(jwt.matchesPasswordResetToken(reset, user));
        assertFalse(jwt.matchesPasswordResetToken(another, user));
    }

    @Test
    void tokensDoNotExposePasswordHash() {
        String token = jwt.generatePasswordResetToken(user());
        String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]), java.nio.charset.StandardCharsets.UTF_8);
        assertFalse(payload.contains("test-only-hash"));
        assertFalse(payload.contains("student@example.invalid"));
    }

    @Test
    void generatedTokenContainsStableUserIdAndConfiguredLifetime() {
        String token = jwt.generateToken(user());
        assertEquals(7L, jwt.getUserIdFromToken(token));
        var claims = Jwts.parserBuilder().setSigningKey(Keys.hmacShaKeyFor(Decoders.BASE64.decode(KEY)))
                .setClock(() -> Date.from(NOW)).build().parseClaimsJws(token).getBody();
        assertEquals("7", claims.getSubject());
        assertEquals("ahu-market", claims.getIssuer());
        assertEquals(Date.from(NOW.plusSeconds(3600)), claims.getExpiration());
        assertFalse(claims.containsKey("role"));
    }

    @Test
    void differentKeyCannotValidateToken() {
        JwtUtil other = new JwtUtil(key((byte) 2), 3600, CLOCK);
        assertNull(other.getUserIdFromToken(jwt.generateToken(user())));
    }

    @Test
    void tamperedSubjectCannotAuthenticate() {
        String[] parts = jwt.generateToken(user()).split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), java.nio.charset.StandardCharsets.UTF_8);
        payload = payload.replace("\"sub\":\"7\"", "\"sub\":\"8\"");
        parts[1] = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertNull(jwt.getUserIdFromToken(String.join(".", parts)));
    }

    @Test
    void expiredTokenIsRejected() {
        String token = jwt.generateToken(user());
        JwtUtil later = new JwtUtil(KEY, 3600, Clock.fixed(NOW.plusSeconds(3601), ZoneOffset.UTC));
        assertFalse(later.validateToken(token));
    }

    @Test
    void tokenWithoutExpirationIsRejected() {
        String token = Jwts.builder().setIssuer("ahu-market").setSubject("7").setIssuedAt(Date.from(NOW))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(KEY)), SignatureAlgorithm.HS512).compact();
        assertNull(jwt.getUserIdFromToken(token));
    }

    @Test
    void tokenWithoutIssuedTimeIsRejected() {
        String token = Jwts.builder().setIssuer("ahu-market").setSubject("7").setExpiration(Date.from(NOW.plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(KEY)), SignatureAlgorithm.HS512).compact();
        assertNull(jwt.getUserIdFromToken(token));
    }

    @Test
    void tokenFromOtherApplicationIsRejected() {
        String token = Jwts.builder().setIssuer("other-app").setSubject("7").setIssuedAt(Date.from(NOW))
                .setExpiration(Date.from(NOW.plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(KEY)), SignatureAlgorithm.HS512).compact();
        assertNull(jwt.getUserIdFromToken(token));
    }

    @Test
    void usernameBasedLegacyTokenCannotBecomeAnotherAccountsIdentity() {
        String token = Jwts.builder().setSubject("7").setIssuedAt(Date.from(NOW))
                .setExpiration(Date.from(NOW.plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(KEY)), SignatureAlgorithm.HS512).compact();
        assertNull(jwt.getUserIdFromToken(token));
    }

    @Test
    void alternateAlgorithmIsRejectedEvenWithSameKey() {
        String token = Jwts.builder().setIssuer("ahu-market").setSubject("7").setIssuedAt(Date.from(NOW))
                .setExpiration(Date.from(NOW.plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(KEY)), SignatureAlgorithm.HS256).compact();
        assertNull(jwt.getUserIdFromToken(token));
    }

    @Test
    void invalidInputDoesNotThrowOrValidate() {
        assertFalse(jwt.validateToken(null));
        assertFalse(jwt.validateToken(""));
        assertFalse(jwt.validateToken("invalid.jwt.payload"));
    }

    @Test
    void userWithoutPersistentIdCannotReceiveToken() {
        User user = new User();
        assertThrows(IllegalArgumentException.class, () -> jwt.generateToken(user));
        assertThrows(IllegalArgumentException.class, () -> jwt.generateToken(null));
        user.setId(-1L);
        assertThrows(IllegalArgumentException.class, () -> jwt.generateToken(user));
    }

    @Test
    void missingWeakAndMalformedKeysAreRejectedAtStartup() {
        assertThrows(IllegalArgumentException.class, () -> new JwtUtil("", 3600, CLOCK));
        assertThrows(IllegalArgumentException.class, () -> new JwtUtil("aGVsbG8=", 3600, CLOCK));
        assertThrows(IllegalArgumentException.class, () -> new JwtUtil("not-a-base64-key!", 3600, CLOCK));
    }

    @Test
    void invalidLifetimeIsRejectedAtStartup() {
        assertThrows(IllegalArgumentException.class, () -> new JwtUtil(KEY, 0, CLOCK));
        assertThrows(IllegalArgumentException.class, () -> new JwtUtil(KEY, -1, CLOCK));
        assertThrows(ArithmeticException.class, () -> new JwtUtil(KEY, Long.MAX_VALUE, CLOCK));
    }
}
