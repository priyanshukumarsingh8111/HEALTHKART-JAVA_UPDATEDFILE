package com.healthkart.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.healthkart.ApiException;
import com.healthkart.model.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Centralized server-side authentication and role-based authorization helper
 * shared across Spring MVC Controllers and Jakarta HttpServlets.
 */
public final class AuthContext {

    private AuthContext() {}

    public static Optional<User> currentUser(HttpServletRequest req) {
        if (req == null) return Optional.empty();
        HttpSession session = req.getSession(false);
        if (session == null) return Optional.empty();
        Object attr = session.getAttribute("user");
        if (attr instanceof User u && u.isActive()) {
            return Optional.of(u);
        }
        return Optional.empty();
    }

    public static User requireUser(HttpServletRequest req) {
        return currentUser(req).orElseThrow(() ->
                ApiException.of(401, "Authentication required. Please sign in to continue."));
    }

    public static User requireRole(HttpServletRequest req, String... allowedRoles) {
        User user = requireUser(req);
        if (!hasRole(user, allowedRoles)) {
            throw ApiException.of(403, "Forbidden: you do not have permission for this operation.");
        }
        return user;
    }

    public static boolean hasRole(User user, String... allowedRoles) {
        if (user == null || user.getRole() == null) return false;
        String role = user.getRole().trim().toUpperCase();
        for (String allowed : allowedRoles) {
            if (allowed != null && allowed.trim().equalsIgnoreCase(role)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isAdmin(User user) {
        return hasRole(user, "ADMIN");
    }

    public static boolean isDoctor(User user) {
        return hasRole(user, "DOCTOR");
    }

    public static boolean isPatient(User user) {
        return hasRole(user, "PATIENT");
    }

    /**
     * Establishes a fresh HTTP session (mitigating session fixation) and stores sanitized user attributes.
     */
    public static HttpSession establishSession(HttpServletRequest req, User user) {
        HttpSession existing = req.getSession(false);
        if (existing != null) {
            existing.invalidate();
        }
        HttpSession session = req.getSession(true);

        User sanitized = new User();
        sanitized.setId(user.getId());
        sanitized.setName(user.getName());
        sanitized.setEmail(user.getEmail());
        sanitized.setPhone(user.getPhone());
        sanitized.setRole(user.getRole() != null ? user.getRole().toUpperCase() : "PATIENT");
        sanitized.setDoctorId(user.getDoctorId());
        sanitized.setAddress(user.getAddress());
        sanitized.setActive(user.isActive());
        sanitized.setCreatedAt(user.getCreatedAt());
        sanitized.setUpdatedAt(user.getUpdatedAt());

        session.setAttribute("user", sanitized);
        session.setAttribute("userId", sanitized.getId());
        session.setAttribute("userEmail", sanitized.getEmail());
        session.setAttribute("userRole", sanitized.getRole());
        session.setAttribute("doctorId", sanitized.getDoctorId());
        return session;
    }

    public static void writeServletJson(HttpServletResponse resp, ObjectMapper mapper, int status, Map<String, Object> body) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        resp.setStatus(status);
        try (PrintWriter out = resp.getWriter()) {
            out.print(mapper.writeValueAsString(body));
            out.flush();
        }
    }

    public static void sendServletError(HttpServletResponse resp, ObjectMapper mapper, int status, String message) throws IOException {
        Map<String, Object> err = new LinkedHashMap<>();
        err.put("success", false);
        err.put("error", message);
        writeServletJson(resp, mapper, status, err);
    }
}
