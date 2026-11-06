package com.taskflow.notification.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * Verifies tokens issued by Core. Same shared secret (JWT_SECRET), same claims:
 * subject = email, userId (number), role. This service never issues tokens.
 */
@Component
public class JwtService {

    private final SecretKey key;

    public JwtService(@Value("${taskflow.jwt.secret}") String secret) {
        // Throws at startup if the secret is shorter than 32 bytes.
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }
}
