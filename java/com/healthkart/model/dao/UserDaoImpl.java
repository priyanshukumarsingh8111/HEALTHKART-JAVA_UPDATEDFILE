package com.healthkart.dao;

import com.healthkart.exception.DatabaseException;
import com.healthkart.model.User;
import com.healthkart.security.PasswordHasher;
import org.springframework.stereotype.Repository;

import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Concrete JDBC implementation of UserDao extending AbstractJdbcDao.
 * Uses Argon2id with unique random salts and a controlled migration path
 * for legacy SHA-256 hashes (plaintext password compatibility removed).
 */
@Repository
public class UserDaoImpl extends AbstractJdbcDao<User, String> implements UserDao {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Override
    protected String getTableName() {
        return "users";
    }

    @Override
    protected String getIdColumnName() {
        return "id";
    }

    @Override
    protected User mapResultSet(ResultSet rs) throws SQLException {
        User u = new User();
        u.setId(rs.getString("id"));
        u.setName(rs.getString("name"));
        u.setEmail(rs.getString("email"));
        u.setPhone(rs.getString("phone"));
        u.setRole(rs.getString("role"));
        u.setPasswordHash(rs.getString("password_hash"));
        u.setDoctorId(rs.getString("doctor_id"));
        u.setAddress(rs.getString("address"));
        u.setActive(rs.getInt("active") == 1);
        u.setCreatedAt(rs.getString("created_at"));
        u.setUpdatedAt(rs.getString("updated_at"));
        return u;
    }

    /**
     * Hashes a plaintext password using Argon2id with a unique random salt.
     */
    public static String hashPassword(String plain) {
        return PasswordHasher.hash(plain);
    }

    @Override
    public User save(User entity) {
        String sql = """
            INSERT INTO users (id, name, email, phone, role, password_hash, doctor_id, address, active, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            String pass = entity.getPasswordHash();
            if (pass == null || pass.isEmpty()) {
                throw new IllegalArgumentException("Password must not be empty when creating a user.");
            }
            if (!PasswordHasher.isArgon2idHash(pass)) {
                pass = hashPassword(pass);
                entity.setPasswordHash(pass);
            }

            ps.setString(1, entity.getId());
            ps.setString(2, entity.getName());
            ps.setString(3, entity.getEmail().toLowerCase().trim());
            ps.setString(4, entity.getPhone());
            ps.setString(5, entity.getRole() != null ? entity.getRole().toUpperCase() : "PATIENT");
            ps.setString(6, pass);
            ps.setString(7, entity.getDoctorId());
            ps.setString(8, entity.getAddress());
            ps.setInt(9, entity.isActive() ? 1 : 0);
            ps.setString(10, entity.getCreatedAt());
            ps.setString(11, entity.getUpdatedAt());

            ps.executeUpdate();
            return entity;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to save user: " + entity.getEmail(), e);
        }
    }

    @Override
    public User update(User entity) {
        String sql = """
            UPDATE users SET name = ?, email = ?, phone = ?, role = ?, doctor_id = ?, address = ?, active = ?, updated_at = ?
            WHERE id = ?
        """;
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, entity.getName());
            ps.setString(2, entity.getEmail().toLowerCase().trim());
            ps.setString(3, entity.getPhone());
            ps.setString(4, entity.getRole());
            ps.setString(5, entity.getDoctorId());
            ps.setString(6, entity.getAddress());
            ps.setInt(7, entity.isActive() ? 1 : 0);
            ps.setString(8, LocalDateTime.now().format(TS_FMT));
            ps.setString(9, entity.getId());

            ps.executeUpdate();
            return entity;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to update user: " + entity.getId(), e);
        }
    }

    @Override
    public Optional<User> findByEmail(String email) {
        if (email == null) return Optional.empty();
        String sql = "SELECT * FROM users WHERE LOWER(email) = LOWER(?) LIMIT 1";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSet(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to query user by email: " + email, e);
        }
        return Optional.empty();
    }

    @Override
    public boolean authenticate(String email, String plainPassword) {
        return login(email, plainPassword).isPresent();
    }

    @Override
    public Optional<User> login(String email, String plainPassword) {
        if (email == null || email.trim().isEmpty() || plainPassword == null || plainPassword.isEmpty()) {
            return Optional.empty();
        }
        Optional<User> opt = findByEmail(email);
        if (opt.isEmpty()) return Optional.empty();

        User user = opt.get();
        if (!user.isActive()) return Optional.empty();

        PasswordHasher.VerificationResult verification = PasswordHasher.verify(plainPassword, user.getPasswordHash());
        if (!verification.matched()) {
            return Optional.empty();
        }

        // Controlled one-time migration: upgrade verified legacy SHA-256 account to Argon2id with unique salt
        if (verification.needsMigration()) {
            String upgradedHash = hashPassword(plainPassword);
            persistUpgradedHash(user.getId(), upgradedHash);
            user.setPasswordHash(upgradedHash);
        }

        return Optional.of(user);
    }

    private void persistUpgradedHash(String userId, String argon2idHash) {
        String sql = "UPDATE users SET password_hash = ?, updated_at = ? WHERE id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, argon2idHash);
            ps.setString(2, LocalDateTime.now().format(TS_FMT));
            ps.setString(3, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Failed to migrate password hash for user: " + userId, e);
        }
    }

    @Override
    public boolean emailExists(String email) {
        if (email == null) return false;
        String sql = "SELECT 1 FROM users WHERE LOWER(email) = LOWER(?) LIMIT 1";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to check email existence: " + email, e);
        }
    }

    @Override
    public boolean updatePassword(String email, String newPlainPassword) {
        if (email == null || newPlainPassword == null || newPlainPassword.isEmpty()) {
            return false;
        }
        String sql = "UPDATE users SET password_hash = ?, updated_at = ? WHERE LOWER(email) = LOWER(?)";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, hashPassword(newPlainPassword));
            ps.setString(2, LocalDateTime.now().format(TS_FMT));
            ps.setString(3, email.trim());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new DatabaseException("Failed to update password for: " + email, e);
        }
    }

    @Override
    public List<User> findByRole(String role) {
        List<User> list = new ArrayList<>();
        String sql = "SELECT * FROM users WHERE UPPER(role) = UPPER(?) ORDER BY name ASC";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, role);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapResultSet(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to query users by role: " + role, e);
        }
        return list;
    }

    @Override
    public Map<String, Object> getPasswordMigrationStats() {
        long argon2id = 0;
        long legacySha256 = 0;
        long resetRequired = 0;
        String sql = "SELECT password_hash FROM users";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                PasswordHasher.HashFormat fmt = PasswordHasher.classifyHash(rs.getString("password_hash"));
                switch (fmt) {
                    case ARGON2ID -> argon2id++;
                    case LEGACY_SHA256 -> legacySha256++;
                    case RESET_REQUIRED -> resetRequired++;
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to collect password migration statistics", e);
        }
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalUsers", argon2id + legacySha256 + resetRequired);
        stats.put("argon2idCount", argon2id);
        stats.put("legacySha256Count", legacySha256);
        stats.put("resetRequiredCount", resetRequired);
        stats.put("legacyMigrationEnabled", PasswordHasher.isAllowLegacySha256Migration());
        return stats;
    }
}
