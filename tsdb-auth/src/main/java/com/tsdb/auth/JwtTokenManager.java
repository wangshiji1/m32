package com.tsdb.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import com.tsdb.common.exception.AuthException;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class JwtTokenManager {

    private final SecretKey secretKey;
    private long expirationMs;

    public JwtTokenManager() {
        this.secretKey = Keys.secretKeyFor(io.jsonwebtoken.SignatureAlgorithm.HS256);
        this.expirationMs = 3600000;
    }

    public JwtTokenManager(String secret, long expirationMs) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
    }

    public String generateToken(UserContext userContext) {
        long now = System.currentTimeMillis();
        long expiryTime = now + expirationMs;

        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", userContext.getUserId());
        claims.put("username", userContext.getUsername());
        claims.put("roles", userContext.getRoles());
        claims.put("permissions", userContext.getPermissions());

        return Jwts.builder()
                .claims(claims)
                .issuedAt(new Date(now))
                .expiration(new Date(expiryTime))
                .signWith(secretKey)
                .compact();
    }

    public String generateToken(String userId, String username, Set<String> roles, Set<String> permissions) {
        UserContext context = new UserContext(userId, username, roles, permissions);
        return generateToken(context);
    }

    public UserContext validateToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            UserContext context = new UserContext();
            context.setUserId(claims.get("userId", String.class));
            context.setUsername(claims.get("username", String.class));

            @SuppressWarnings("unchecked")
            List<String> rolesList = claims.get("roles", List.class);
            if (rolesList = claims.get("roles", List.class));
            context.setRoles(rolesList != null ? new HashSet<>(rolesList) : new HashSet<>());

            @SuppressWarnings("unchecked")
            List<String> permissionsList = claims.get("permissions", List.class);
            context.setPermissions(permissionsList != null ? new HashSet<>(permissionsList) : new HashSet<>());

            context.setExpiresAt(claims.getExpiration().getTime());

            if (context.isExpired()) {
                throw new AuthException("Token has expired");
            }

            return context;
        } catch (AuthException e) {
            throw e;
        } catch (Exception e) {
            throw new AuthException("Invalid token: " + e.getMessage());
        }
    }

    public boolean isTokenValid(String token) {
        try {
            validateToken(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public String refreshToken(String token) {
        UserContext context = validateToken(token);
        return generateToken(context);
    }

    public void setSecretKey(String secret) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public void setExpirationMs(long expirationMs) {
        this.expirationMs = expirationMs;
    }
}
