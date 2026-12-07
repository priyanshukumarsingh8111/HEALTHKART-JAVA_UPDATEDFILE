package com.healthkart.security;

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Cryptographic password hashing and controlled migration helper.
 *
 * Uses Argon2id (with per-password 16-byte SecureRandom salt) for all new and
 * migrated passwords. Plaintext password comparisons are strictly prohibited.
 * Legacy unsalted SHA-256 hashes (64-char hex) are accepted only when legacy
 * migration is enabled and are immediately upgraded to Argon2id on login.
 */
public final class PasswordHasher {

    public enum HashFormat {
        ARGON2ID,
        LEGACY_SHA256,
        RESET_REQUIRED
    }

    public record VerificationResult(boolean matched, boolean needsMigration, HashFormat format) {}

    private static final Pattern SHA256_HEX_PATTERN = Pattern.compile("^[0-9a-fA-F]{64}$");

    // Argon2id: 16-byte salt, 32-byte hash, 1 thread, 16 MB memory, 2 iterations
    private static final Argon2PasswordEncoder ARGON2_ENCODER = new Argon2PasswordEncoder(16, 32, 1, 16384, 2);

    private static volatile boolean allowLegacySha256Migration = resolveMigrationFlag();

    private PasswordHasher() {}

    private static boolean resolveMigrationFlag() {
        String prop = System.getProperty("healthkart.security.allow-legacy-sha256-migration");
        if (prop == null || prop.isBlank()) {
            prop = System.getenv("HEALTHKART_ALLOW_LEGACY_SHA256_MIGRATION");
        }
        return prop == null || prop.isBlank() || Boolean.parseBoolean(prop.trim());
    }

    public static void setAllowLegacySha256Migration(boolean allow) {
        allowLegacySha256Migration = allow;
    }

    public static boolean isAllowLegacySha256Migration() {
        return allowLegacySha256Migration;
    }

    /**
     * Hashes a plain password using Argon2id with a fresh unique random salt.
     */
    public static String hash(String plainPassword) {
        if (plainPassword == null || plainPassword.isEmpty()) {
            throw new IllegalArgumentException("Password must not be empty.");
        }
        return ARGON2_ENCODER.encode(plainPassword);
    }

    /**
     * Classifies a stored hash value without verifying a password.
     */
    public static HashFormat classifyHash(String storedHash) {
        if (storedHash == null || storedHash.isBlank()) {
            return HashFormat.RESET_REQUIRED;
        }
        if (storedHash.startsWith("$argon2id$")) {
            return HashFormat.ARGON2ID;
        }
        if (SHA256_HEX_PATTERN.matcher(storedHash).matches()) {
            return HashFormat.LEGACY_SHA256;
        }
        return HashFormat.RESET_REQUIRED;
    }

    public static boolean isArgon2idHash(String value) {
        return value != null && value.startsWith("$argon2id$");
    }

    /**
     * Verifies a candidate plain password against the stored hash.
     * Never matches plaintext passwords stored directly in the database.
     */
    public static VerificationResult verify(String plainPassword, String storedHash) {
        HashFormat format = classifyHash(storedHash);
        if (plainPassword == null || plainPassword.isEmpty()) {
            return new VerificationResult(false, false, format);
        }

        if (format == HashFormat.ARGON2ID) {
            boolean ok = ARGON2_ENCODER.matches(plainPassword, storedHash);
            return new VerificationResult(ok, false, format);
        }

        if (format == HashFormat.LEGACY_SHA256 && allowLegacySha256Migration) {
            byte[] candidateDigest = sha256HexBytes(plainPassword);
            byte[] expectedDigest = storedHash.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII);
            boolean ok = MessageDigest.isEqual(candidateDigest, expectedDigest);
            return new VerificationResult(ok, ok, format);
        }

        return new VerificationResult(false, false, format);
    }

    /**
     * Legacy SHA-256 helper used solely to verify pre-migration accounts during controlled upgrade.
     */
    public static String legacySha256Hex(String plainPassword) {
        return new String(sha256HexBytes(plainPassword), StandardCharsets.US_ASCII);
    }

    private static byte[] sha256HexBytes(String plainPassword) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(plainPassword.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString().getBytes(StandardCharsets.US_ASCII);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }
}
