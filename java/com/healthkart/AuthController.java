package com.healthkart;

import com.healthkart.dao.UserDao;
import com.healthkart.model.User;
import com.healthkart.security.AuthContext;
import com.healthkart.security.WsTokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

import static com.healthkart.Util.*;

/**
 * Authentication REST Controller providing password-verified login,
 * role-restricted registration, session management, and WebSocket token issuance.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserDao userDao;
    private final WsTokenService wsTokenService;

    public AuthController(UserDao userDao, WsTokenService wsTokenService) {
        this.userDao = userDao;
        this.wsTokenService = wsTokenService;
    }

    /**
     * Authenticates user strictly using email AND password against the database.
     * Never accepts passwordless logins or client-supplied role/doctorId overrides.
     */
    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody(required = false) Map<String, Object> raw,
                                                     HttpServletRequest request) {
        Map<String, Object> b = body(raw);
        String email = s(b.get("email"));
        String password = s(b.get("password"));

        if (email == null || email.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(m("success", false, "error", "Please provide a valid email address."));
        }
        if (password == null || password.isEmpty()) {
            return ResponseEntity.badRequest().body(m("success", false, "error", "Password is required."));
        }

        Optional<User> opt = userDao.login(email, password);
        if (opt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(m(
                    "success", false,
                    "error", "Invalid email or password."
            ));
        }

        User user = opt.get();
        HttpSession session = AuthContext.establishSession(request, user);
        String wsToken = wsTokenService.issueToken(user);

        return ResponseEntity.ok(m(
                "success", true,
                "message", "Login successful! Welcome back, " + user.getName() + ".",
                "user", formatUser(user),
                "wsToken", wsToken,
                "token", "hk_session_" + session.getId()
        ));
    }

    /**
     * Registers a new account in the relational database via JDBC.
     * Public self-registration is restricted to PATIENT accounts; DOCTOR/ADMIN creation requires an ADMIN session.
     */
    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@RequestBody(required = false) Map<String, Object> raw,
                                                        HttpServletRequest request) {
        Map<String, Object> b = body(raw);
        String name = s(b.get("name"));
        String email = s(b.get("email"));
        String password = s(b.get("password"));
        String phone = s(b.getOrDefault("phone", ""));
        String requestedRole = s(b.getOrDefault("role", "PATIENT"));
        String doctorId = s(b.get("doctorId"));
        String address = s(b.getOrDefault("address", ""));

        if (name == null || name.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(m("success", false, "error", "Full name is required."));
        }
        if (email == null || !email.contains("@")) {
            return ResponseEntity.badRequest().body(m("success", false, "error", "Valid email address is required."));
        }
        if (password == null || password.length() < 6) {
            return ResponseEntity.badRequest().body(m("success", false, "error", "Password must be at least 6 characters."));
        }

        String targetRole = requestedRole != null ? requestedRole.trim().toUpperCase() : "PATIENT";
        if (!"PATIENT".equals(targetRole)) {
            Optional<User> caller = AuthContext.currentUser(request);
            if (caller.isEmpty() || !AuthContext.isAdmin(caller.get())) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(m(
                        "success", false,
                        "error", "Self-registration is restricted to patient accounts. Contact an administrator for doctor or admin access."
                ));
            }
            if (!"DOCTOR".equals(targetRole) && !"ADMIN".equals(targetRole)) {
                return ResponseEntity.badRequest().body(m("success", false, "error", "Invalid role specified."));
            }
        }

        if (userDao.emailExists(email)) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(m(
                    "success", false,
                    "error", "An account with this email address already exists. Please sign in instead."
            ));
        }

        User user = new User("usr-" + rand6(), name.trim(), email.trim().toLowerCase(),
                phone != null ? phone.trim() : "",
                targetRole,
                password,
                "DOCTOR".equals(targetRole) ? doctorId : null);
        user.setAddress(address);
        user.setCreatedAt(now());
        user.setUpdatedAt(now());

        User saved = userDao.save(user);

        Optional<User> caller = AuthContext.currentUser(request);
        HttpSession session = null;
        if (caller.isEmpty() || !AuthContext.isAdmin(caller.get())) {
            session = AuthContext.establishSession(request, saved);
        } else {
            session = request.getSession(false);
        }

        String wsToken = wsTokenService.issueToken(saved);
        return ResponseEntity.status(HttpStatus.CREATED).body(m(
                "success", true,
                "message", "Account registered successfully!",
                "user", formatUser(saved),
                "wsToken", wsToken,
                "token", session != null ? "hk_session_" + session.getId() : null
        ));
    }

    /**
     * Returns currently authenticated user from HTTP session along with a fresh WebSocket token.
     */
    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me(HttpServletRequest request) {
        Optional<User> current = AuthContext.currentUser(request);
        if (current.isPresent()) {
            User user = current.get();
            return ResponseEntity.ok(m(
                    "success", true,
                    "authenticated", true,
                    "user", formatUser(user),
                    "wsToken", wsTokenService.issueToken(user)
            ));
        }
        return ResponseEntity.ok(m("success", true, "authenticated", false, "user", null));
    }

    /**
     * Issues a fresh signed WebSocket token for an already-authenticated HTTP session.
     */
    @GetMapping("/ws-token")
    public ResponseEntity<Map<String, Object>> wsToken(HttpServletRequest request) {
        User user = AuthContext.requireUser(request);
        return ResponseEntity.ok(m(
                "success", true,
                "wsToken", wsTokenService.issueToken(user),
                "email", user.getEmail(),
                "role", user.getRole() != null ? user.getRole().toLowerCase() : "patient"
        ));
    }

    /**
     * Authenticated password change endpoint using Argon2id hashing.
     */
    @PostMapping("/change-password")
    public ResponseEntity<Map<String, Object>> changePassword(@RequestBody(required = false) Map<String, Object> raw,
                                                              HttpServletRequest request) {
        User user = AuthContext.requireUser(request);
        Map<String, Object> b = body(raw);
        String currentPassword = s(b.get("currentPassword"));
        String newPassword = s(b.get("newPassword"));

        if (currentPassword == null || newPassword == null || newPassword.length() < 6) {
            return ResponseEntity.badRequest().body(m(
                    "success", false,
                    "error", "Current password and a new password (minimum 6 characters) are required."
            ));
        }
        if (userDao.login(user.getEmail(), currentPassword).isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(m(
                    "success", false,
                    "error", "Current password is incorrect."
            ));
        }

        userDao.updatePassword(user.getEmail(), newPassword);
        return ResponseEntity.ok(m("success", true, "message", "Password updated securely with Argon2id."));
    }

    /**
     * Logs out the user and invalidates HTTP Servlet Session.
     */
    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return ResponseEntity.ok(m("success", true, "message", "Logged out successfully."));
    }

    /**
     * Lists non-sensitive demo account metadata (never exposes passwords over API).
     */
    @GetMapping("/demo-users")
    public Map<String, Object> demoUsers() {
        List<Map<String, String>> demos = List.of(
                Map.of("role", "doctor", "name", "Dr. Rahul Sharma", "email", "rahul@healthkart.com", "doctorId", "rahul", "desc", "General Physician"),
                Map.of("role", "doctor", "name", "Dr. Priya Mehta", "email", "priya@healthkart.com", "doctorId", "priya", "desc", "Dermatologist"),
                Map.of("role", "doctor", "name", "Dr. Amit Verma", "email", "amit@healthkart.com", "doctorId", "amit", "desc", "Cardiologist"),
                Map.of("role", "patient", "name", "Priya Sharma", "email", "priya@example.com", "desc", "Registered Patient"),
                Map.of("role", "patient", "name", "Rahul Verma", "email", "rahul@example.com", "desc", "Registered Patient"),
                Map.of("role", "admin", "name", "System Admin", "email", "admin@healthkart.com", "desc", "System Administrator")
        );
        return m("success", true, "demoUsers", demos);
    }

    private Map<String, Object> formatUser(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("name", u.getName());
        m.put("email", u.getEmail());
        m.put("phone", u.getPhone());
        m.put("role", u.getRole() != null ? u.getRole().toLowerCase() : "patient");
        m.put("doctorId", u.getDoctorId());
        if (u.getDoctorId() != null && !u.getDoctorId().isBlank()) {
            m.put("profileImage", "/images/doctors/" + u.getDoctorId().trim().toLowerCase() + ".jpg");
        }
        m.put("address", u.getAddress());
        m.put("roleDescription", u.getRoleDescription());
        m.put("createdAt", u.getCreatedAt());
        return m;
    }
}
