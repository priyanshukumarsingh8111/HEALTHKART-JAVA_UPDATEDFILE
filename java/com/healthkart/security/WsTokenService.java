package com.healthkart.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.healthkart.model.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Issues and verifies HMAC-SHA256 signed authentication tokens for WebSocket (Socket.IO)
 * handshakes and consultation room authorization.
 */
@Service
public class WsTokenService {

    public record TokenClaims(String userId, String email, String role, String doctorId, long expiresAtEpochSec) {}

    private static final long DEFAULT_TTL_SECONDS = 8 * 60 * 60; // 8 hours
    private static volatile WsTokenService activeInstance;

    private final byte[] secretKey;
    private final ObjectMapper mapper = new ObjectMapper();

    public WsTokenService(@Value("${healthkart.security.token-secret:}") String configuredSecret) {
        String envSecret = (configuredSecret != null && !configuredSecret.isBlank())
                ? configuredSecret.trim()
                : resolveEnvSecret();

        if (envSecret != null && envSecret.length() >= 16) {
            this.secretKey = envSecret.getBytes(StandardCharsets.UTF_8);
        } else {
            byte[] randomKey = new byte[32];
            new SecureRandom().nextBytes(randomKey);
            this.secretKey = randomKey;
        }
        activeInstance = this;
    }

    private static String resolveEnvSecret() {
        String v = System.getProperty("healthkart.security.token-secret");
        if (v == null || v.isBlank()) v = System.getenv("HEALTHKART_TOKEN_SECRET");
        return v;
    }

    /**
     * Allows non-Spring servlets to share the same active token issuer/verifier.
     */
    public static WsTokenService getActiveInstance() {
        if (activeInstance == null) {
            synchronized (WsTokenService.class) {
                if (activeInstance == null) {
                    activeInstance = new WsTokenService("");
                }
            }
        }
        return activeInstance;
    }

    public String issueToken(User user) {
        return issueToken(user, DEFAULT_TTL_SECONDS);
    }

    public String issueToken(User user, long ttlSeconds) {
        if (user == null || user.getEmail() == null) {
            throw new IllegalArgumentException("Authenticated user required to issue WebSocket token.");
        }
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("uid", user.getId());
            payload.put("email", user.getEmail().toLowerCase().trim());
            payload.put("role", user.getRole() != null ? user.getRole().toUpperCase() : "PATIENT");
            payload.put("doctorId", user.getDoctorId() != null ? user.getDoctorId() : "");
            payload.put("exp", Instant.now().getEpochSecond() + ttlSeconds);

            byte[] payloadBytes = mapper.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8);
            String encodedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(payloadBytes);
            String signature = sign(encodedPayload);
            return encodedPayload + "." + signature;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sign WebSocket token", e);
        }
    }

    public Optional<TokenClaims> verifyToken(String token) {
        if (token == null || token.isBlank()) return Optional.empty();
        String trimmed = token.trim();
        int dot = trimmed.indexOf('.');
        if (dot <= 0 || dot >= trimmed.length() - 1) return Optional.empty();

        String encodedPayload = trimmed.substring(0, dot);
        String providedSig = trimmed.substring(dot + 1);

        try {
            String expectedSig = sign(encodedPayload);
            if (!MessageDigest.isEqual(
                    expectedSig.getBytes(StandardCharsets.US_ASCII),
                    providedSig.getBytes(StandardCharsets.US_ASCII))) {
                return Optional.empty();
            }

            byte[] decoded = Base64.getUrlDecoder().decode(encodedPayload);
            @SuppressWarnings("unchecked")
            Map<String, Object> payload = mapper.readValue(decoded, Map.class);

            long exp = ((Number) payload.get("exp")).longValue();
            if (Instant.now().getEpochSecond() > exp) {
                return Optional.empty();
            }

            String uid = stringOrNull(payload.get("uid"));
            String email = stringOrNull(payload.get("email"));
            String role = stringOrNull(payload.get("role"));
            String doctorId = stringOrNull(payload.get("doctorId"));
            if (email == null || role == null) return Optional.empty();

            return Optional.of(new TokenClaims(uid, email, role, doctorId, exp));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private String sign(String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secretKey, "HmacSHA256"));
        byte[] sig = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(sig);
    }

    private static String stringOrNull(Object o) {
        if (o == null) return null;
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? null : s;
    }
}
