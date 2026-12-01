package com.example.campussecondhand.util;

import com.example.campussecondhand.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Arrays;
import java.util.Date;
import java.util.Base64;
import java.util.UUID;

@Component
public class JwtUtil {
    private static final String ISSUER = "ahu-market";
    private final SecretKey signingKey;
    private final long lifetimeMillis;
    private final Clock clock;
    private final JwtParser parser;

    @Autowired
    public JwtUtil(@Value("${jwt.secret:}") String encodedSecret,
                   @Value("${jwt.expiration:86400}") long expirationSeconds) {
        this(encodedSecret, expirationSeconds, Clock.systemUTC());
    }

    public JwtUtil(String encodedSecret, long expirationSeconds, Clock clock) {
        byte[] secret;
        try {
            secret = Decoders.BASE64.decode(encodedSecret);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("JWT_SECRET must be a Base64-encoded random key of at least 64 bytes");
        }
        try {
            if (secret.length < 64) {
                throw new IllegalArgumentException("JWT_SECRET must contain at least 64 random bytes");
            }
            signingKey = Keys.hmacShaKeyFor(secret);
        } finally {
            Arrays.fill(secret, (byte) 0);
        }
        if (expirationSeconds <= 0) {
            throw new IllegalArgumentException("jwt.expiration must be positive");
        }
        lifetimeMillis = Math.multiplyExact(expirationSeconds, 1000);
        this.clock = clock;
        parser = Jwts.parserBuilder()
                .requireIssuer(ISSUER)
                .setSigningKey(signingKey)
                .setClock(() -> Date.from(clock.instant()))
                .build();
    }

    public String generateToken(User user) {
        return generate(user, "access", lifetimeMillis);
    }

    public String generatePasswordResetToken(User user) {
        return generate(user, "password-reset", 15 * 60 * 1000L);
    }

    private String generate(User user, String purpose, long lifetime) {
        if (user == null || user.getId() == null || user.getId() <= 0) {
            throw new IllegalArgumentException("A persistent user ID is required");
        }
        Date now = Date.from(clock.instant());
        Date expires = new Date(Math.addExact(now.getTime(), lifetime));
        return Jwts.builder()
                .setIssuer(ISSUER)
                .setSubject(user.getId().toString())
                .setId(UUID.randomUUID().toString())
                .claim("purpose", purpose)
                .claim("credential", credentialStamp(user))
                .setIssuedAt(now)
                .setExpiration(expires)
                .signWith(signingKey, SignatureAlgorithm.HS512)
                .compact();
    }

    public Long getUserIdFromToken(String token) {
        Claims claims = readClaims(token, "access");
        return claims == null ? null : Long.valueOf(claims.getSubject());
    }

    public Long getUserIdFromPasswordResetToken(String token) {
        Claims claims = readClaims(token, "password-reset");
        return claims == null ? null : Long.valueOf(claims.getSubject());
    }

    public boolean hasCurrentCredentials(String token, User user) {
        return matchesCredentials(readClaims(token, "access"), user);
    }

    public boolean matchesPasswordResetToken(String token, User user) {
        return matchesCredentials(readClaims(token, "password-reset"), user);
    }

    private boolean matchesCredentials(Claims claims, User user) {
        if (claims == null || user == null || user.getId() == null
                || !user.getId().toString().equals(claims.getSubject())) return false;
        String stamp = claims.get("credential", String.class);
        return stamp != null && MessageDigest.isEqual(stamp.getBytes(StandardCharsets.UTF_8),
                credentialStamp(user).getBytes(StandardCharsets.UTF_8));
    }

    // A keyed stamp revokes access sessions and all reset links when the stored password changes.
    // It never exposes the stored BCrypt hash in the JWT payload.
    private String credentialStamp(User user) {
        byte[] key = signingKey.getEncoded();
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            String value = "credential-v1\u0000" + user.getId() + "\u0000"
                    + user.getPassword() + "\u0000" + user.getEmail();
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Credential signing is unavailable", e);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    private Claims readClaims(String token, String purpose) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            Jws<Claims> signed = parser.parseClaimsJws(token);
            Claims claims = signed.getBody();
            if (!SignatureAlgorithm.HS512.getValue().equals(signed.getHeader().getAlgorithm())
                    || !purpose.equals(claims.get("purpose", String.class))
                    || claims.getIssuedAt() == null || claims.getExpiration() == null
                    || !claims.getExpiration().after(claims.getIssuedAt())) {
                return null;
            }
            long userId = Long.parseLong(claims.getSubject());
            return userId > 0 ? claims : null;
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    public boolean validateToken(String token) {
        return getUserIdFromToken(token) != null;
    }
}
