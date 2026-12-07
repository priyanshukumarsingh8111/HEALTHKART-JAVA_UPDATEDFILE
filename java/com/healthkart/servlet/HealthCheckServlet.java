package com.healthkart.servlet;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.healthkart.db.DatabaseConnectionManager;
import com.healthkart.model.User;
import com.healthkart.security.AuthContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Standard Java HttpServlet reporting application health and JDBC connectivity.
 * Detailed database diagnostics are restricted to authenticated ADMIN users.
 */
public class HealthCheckServlet extends HttpServlet {

    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        Map<String, Object> status = new LinkedHashMap<>();

        boolean dbOk = false;
        String dbInfo = "";
        try (Connection conn = DatabaseConnectionManager.getInstance().getConnection()) {
            dbOk = !conn.isClosed();
            DatabaseMetaData meta = conn.getMetaData();
            dbInfo = meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion();
        } catch (Exception e) {
            dbInfo = "Unavailable";
        }

        status.put("status", dbOk ? "UP" : "DEGRADED");
        status.put("application", "HealthKart Healthcare & Pharmacy System");
        status.put("databaseConnected", dbOk);
        status.put("serverTime", java.time.LocalDateTime.now().toString());

        Optional<User> caller = AuthContext.currentUser(req);
        if (caller.isPresent() && AuthContext.isAdmin(caller.get())) {
            status.put("servletContainer", req.getServletContext().getServerInfo());
            status.put("databaseInfo", dbInfo);
        }

        try (PrintWriter out = resp.getWriter()) {
            out.print(mapper.writeValueAsString(status));
            out.flush();
        }
    }
}
