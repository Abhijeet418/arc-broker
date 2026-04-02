package com.broker.auth.service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Slf4j
@Service
public class JwtService {

    private final SecretKey signingKey;
    private final Duration accessTokenExpiry;
    private final StringRedisTemplate redis;

    private static final String BLACKLIST_PREFIX = "session:blacklist:";

    public JwtService(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.access-token-expiry-minutes}") int accessMinutes,
            StringRedisTemplate redis) {
        this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(
                java.util.Base64.getEncoder().encodeToString(secret.getBytes())));
        this.accessTokenExpiry = Duration.ofMinutes(accessMinutes);
        this.redis = redis;
    }

    public String generateAccessToken(UUID userId, String email) {
        Instant now = Instant.now();
        Instant expiry = now.plus(accessTokenExpiry);

        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(userId.toString())
                .claim("email", email)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey)
                .compact();
    }

    public long getAccessTokenExpirySeconds() {
        return accessTokenExpiry.toSeconds();
    }

    public Claims parseAndValidate(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        // Check if JTI is blacklisted (logout)
        String jti = claims.getId();
        if (jti != null && Boolean.TRUE.equals(redis.hasKey(BLACKLIST_PREFIX + jti))) {
            throw new io.jsonwebtoken.JwtException("Token has been revoked");
        }

        return claims;
    }

    public void blacklist(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String jti = claims.getId();
            if (jti == null) return;

            // Blacklist until the token's natural expiry
            Instant expiry = claims.getExpiration().toInstant();
            Duration ttl = Duration.between(Instant.now(), expiry);
            if (!ttl.isNegative() && !ttl.isZero()) {
                redis.opsForValue().set(BLACKLIST_PREFIX + jti, "1", ttl);
            }
        } catch (io.jsonwebtoken.JwtException e) {
            // Token is already invalid/expired — no need to blacklist
            log.debug("Token already invalid during blacklist attempt: {}", e.getMessage());
        } catch (Exception e) {
            // Redis or other infrastructure failure — token won't be blacklisted
            log.error("Failed to blacklist token — it will remain valid until natural expiry", e);
        }
    }

    public String generateRefreshTokenString() {
        return UUID.randomUUID().toString();
    }
}
