package com.healthkart;

import com.healthkart.dao.UserDao;
import com.healthkart.model.User;
import com.healthkart.security.AuthContext;
import com.healthkart.security.PasswordHasher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

import static com.healthkart.Util.*;

/**
 * Administrative Operations Controller (ADMIN role strictly enforced).
 * Provides user role management, account activation/deactivation, and
 * controlled password migration telemetry.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UserDao userDao;

    public AdminController(UserDao userDao) {
        this.userDao = userDao;
    }

    @GetMapping("/users")
    public Map<String, Object> listUsers(HttpServletRequest request) {
        AuthContext.requireRole(request, "ADMIN");
        List<User> all = userDao.findAll();
        List<Map<String, Object>> sanitized = new ArrayList<>();
        for (User u : all) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", u.getId());
            row.put("name", u.getName());
            row.put("email", u.getEmail());
            row.put("role", u.getRole());
            row.put("doctorId", u.getDoctorId());
            row.put("active", u.isActive());
            row.put("passwordFormat", PasswordHasher.classifyHash(u.getPasswordHash()).name());
            row.put("createdAt", u.getCreatedAt());
            row.put("updatedAt", u.getUpdatedAt());
            sanitized.add(row);
        }
        return m("success", true, "count", sanitized.size(), "users", sanitized);
    }

    @GetMapping("/password-migration-status")
    public Map<String, Object> migrationStatus(HttpServletRequest request) {
        AuthContext.requireRole(request, "ADMIN");
        Map<String, Object> stats = new LinkedHashMap<>(userDao.getPasswordMigrationStats());
        stats.put("success", true);
        return stats;
    }

    @PostMapping("/password-migration/legacy-mode")
    public Map<String, Object> toggleLegacyMigration(@RequestBody(required = false) Map<String, Object> raw,
                                                     HttpServletRequest request) {
        AuthContext.requireRole(request, "ADMIN");
        Map<String, Object> b = body(raw);
        boolean enabled = Boolean.parseBoolean(String.valueOf(b.getOrDefault("enabled", "false")));
        PasswordHasher.setAllowLegacySha256Migration(enabled);
        return m("success", true, "legacyMigrationEnabled", PasswordHasher.isAllowLegacySha256Migration());
    }

    @PostMapping("/users/{id}/toggle-active")
    public ResponseEntity<Map<String, Object>> toggleActive(@PathVariable("id") String id,
                                                            HttpServletRequest request) {
        User admin = AuthContext.requireRole(request, "ADMIN");
        User target = userDao.findById(id).orElseThrow(() -> ApiException.of(404, "User not found."));
        if (admin.getId().equals(target.getId())) {
            throw ApiException.of(400, "Administrators cannot deactivate their own active account.");
        }
        target.setActive(!target.isActive());
        userDao.update(target);
        return ResponseEntity.ok(m("success", true, "id", target.getId(), "active", target.isActive()));
    }
}
