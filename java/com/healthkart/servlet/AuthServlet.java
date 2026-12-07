package com.healthkart.servlet;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.healthkart.dao.UserDao;
import com.healthkart.dao.UserDaoImpl;
import com.healthkart.model.User;
import com.healthkart.security.AuthContext;
import com.healthkart.security.WsTokenService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Standard Java HttpServlet handling authentication and user sessions.
 * Enforces mandatory password verification on every login, Argon2id hashing,
 * session rotation, and role-safe registration.
 */
public class AuthServlet extends HttpServlet {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final UserDao userDao;
    private final WsTokenService wsTokenService;
    private final ObjectMapper mapper;

    public AuthServlet() {
        this(new UserDaoImpl(), WsTokenService.getActiveInstance());
    }

    public AuthServlet(UserDao userDao) {
        this(userDao, WsTokenService.getActiveInstance());
    }

    public AuthServlet(UserDao userDao, WsTokenService wsTokenService) {
        this.userDao = userDao;
        this.wsTokenService = wsTokenService != null ? wsTokenService : WsTokenService.getActiveInstance();
        this.mapper = new ObjectMapper();
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        Map<String, Object> result = new LinkedHashMap<>();
        Optional<User> current = AuthContext.currentUser(req);

        if (current.isPresent()) {
            User u = current.get();
            result.put("success", true);
            result.put("authenticated", true);
            result.put("user", sanitizeUser(u));
            result.put("role", u.getRole());
            result.put("email", u.getEmail());
            result.put("wsToken", wsTokenService.issueToken(u));
        } else {
            result.put("success", true);
            result.put("authenticated", false);
            result.put("message", "No active servlet session. Please log in.");
        }

        AuthContext.writeServletJson(resp, mapper, HttpServletResponse.SC_OK, result);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        Map<String, Object> body = extractParamsOrJson(req);
        String action = str(body.get("action"), req.getParameter("action"));
        if (action == null) action = "login";

        String email = str(body.get("email"), req.getParameter("email"));
        String password = str(body.get("password"), req.getParameter("password"));
        Map<String, Object> result = new LinkedHashMap<>();

        if ("logout".equalsIgnoreCase(action)) {
            HttpSession session = req.getSession(false);
            if (session != null) session.invalidate();
            result.put("success", true);
            result.put("message", "Servlet session invalidated successfully.");
            AuthContext.writeServletJson(resp, mapper, HttpServletResponse.SC_OK, result);
            return;
        }

        if ("register".equalsIgnoreCase(action)) {
            String name = str(body.get("name"), req.getParameter("name"));
            String requestedRole = str(body.get("role"), req.getParameter("role"));
            String phone = str(body.get("phone"), req.getParameter("phone"));
            String doctorId = str(body.get("doctorId"), req.getParameter("doctorId"));

            if (name == null || email == null || !email.contains("@") || password == null || password.length() < 6) {
                AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_BAD_REQUEST,
                        "Valid name, email, and password (minimum 6 characters) are required.");
                return;
            }

            String targetRole = (requestedRole != null && !requestedRole.isBlank())
                    ? requestedRole.trim().toUpperCase()
                    : "PATIENT";
            if (!"PATIENT".equals(targetRole)) {
                Optional<User> caller = AuthContext.currentUser(req);
                if (caller.isEmpty() || !AuthContext.isAdmin(caller.get())) {
                    AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_FORBIDDEN,
                            "Forbidden: self-registration is restricted to PATIENT accounts.");
                    return;
                }
            }

            if (userDao.emailExists(email)) {
                AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_CONFLICT,
                        "Email already registered in database.");
                return;
            }

            String nowStr = LocalDateTime.now().format(TS_FMT);
            User u = new User("usr-" + UUID.randomUUID().toString().substring(0, 8),
                    name.trim(), email.trim().toLowerCase(), phone, targetRole, password,
                    "DOCTOR".equals(targetRole) ? doctorId : null);
            u.setCreatedAt(nowStr);
            u.setUpdatedAt(nowStr);
            userDao.save(u);

            Optional<User> caller = AuthContext.currentUser(req);
            if (caller.isEmpty() || !AuthContext.isAdmin(caller.get())) {
                AuthContext.establishSession(req, u);
            }

            result.put("success", true);
            result.put("message", "User registered via HttpServlet!");
            result.put("email", u.getEmail());
            result.put("role", u.getRole());
            result.put("user", sanitizeUser(u));
            result.put("wsToken", wsTokenService.issueToken(u));
            AuthContext.writeServletJson(resp, mapper, HttpServletResponse.SC_CREATED, result);
            return;
        }

        // Default: login — ALWAYS require and verify both email and password
        if (email == null || email.trim().isEmpty() || password == null || password.isEmpty()) {
            AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_BAD_REQUEST,
                    "Both email and password are required.");
            return;
        }

        Optional<User> opt = userDao.login(email, password);
        if (opt.isPresent()) {
            User u = opt.get();
            AuthContext.establishSession(req, u);
            result.put("success", true);
            result.put("message", "Authenticated successfully via HttpServlet.");
            result.put("name", u.getName());
            result.put("email", u.getEmail());
            result.put("role", u.getRole());
            result.put("doctorId", u.getDoctorId());
            result.put("roleDescription", u.getRoleDescription());
            result.put("user", sanitizeUser(u));
            result.put("wsToken", wsTokenService.issueToken(u));
            AuthContext.writeServletJson(resp, mapper, HttpServletResponse.SC_OK, result);
        } else {
            AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_UNAUTHORIZED,
                    "Invalid email or password.");
        }
    }

    private Map<String, Object> extractParamsOrJson(HttpServletRequest req) {
        String ct = req.getContentType();
        if (ct != null && ct.toLowerCase().contains("application/json")) {
            try {
                byte[] bytes = req.getInputStream().readAllBytes();
                if (bytes.length > 0) {
                    return mapper.readValue(bytes, new TypeReference<LinkedHashMap<String, Object>>() {});
                }
            } catch (Exception ignored) {}
        }
        return Map.of();
    }

    private static String str(Object bodyVal, String paramVal) {
        if (bodyVal != null) {
            String s = String.valueOf(bodyVal).trim();
            if (!s.isEmpty()) return s;
        }
        if (paramVal != null) {
            String s = paramVal.trim();
            if (!s.isEmpty()) return s;
        }
        return null;
    }

    private static Map<String, Object> sanitizeUser(User u) {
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
        return m;
    }
}
