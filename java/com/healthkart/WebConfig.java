package com.healthkart;

import com.corundumstudio.socketio.AuthorizationResult;
import com.corundumstudio.socketio.Configuration;
import com.corundumstudio.socketio.HandshakeData;
import com.corundumstudio.socketio.SocketIOServer;
import com.healthkart.dao.AppointmentDao;
import com.healthkart.dao.MedicineDao;
import com.healthkart.dao.PrescriptionDao;
import com.healthkart.dao.UserDao;
import com.healthkart.security.WsTokenService;
import com.healthkart.servlet.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.*;

/**
 * Web Configuration:
 * - Explicit trusted CORS origin allowlist (never '*')
 * - Authenticated Socket.IO server with explicit origin allowlist & handshake token verification
 * - Static resource locations and clean view routes
 * - Standard Jakarta HttpServlets and Security Filter registrations
 */
@org.springframework.context.annotation.Configuration
public class WebConfig implements WebMvcConfigurer {

    private static final List<String> DEFAULT_TRUSTED_ORIGINS =
            List.of("http://localhost:3000", "http://127.0.0.1:3000", "http://localhost:5500", "http://127.0.0.1:5500");

    private final List<String> trustedOrigins;

    public WebConfig(@Value("${healthkart.security.allowed-origins:http://localhost:3000,http://127.0.0.1:3000,http://localhost:5500,http://127.0.0.1:5500}") String originsCsv) {
        this.trustedOrigins = parseTrustedOrigins(originsCsv);
    }

    public static List<String> parseTrustedOrigins(String originsCsv) {
        List<String> list = new ArrayList<>();
        if (originsCsv != null) {
            for (String part : originsCsv.split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty() && !"*".equals(trimmed)) {
                    list.add(trimmed);
                }
            }
        }
        return list.isEmpty() ? DEFAULT_TRUSTED_ORIGINS : Collections.unmodifiableList(list);
    }

    public static boolean isOriginTrusted(String origin, List<String> allowedOrigins) {
        if (origin == null || origin.isBlank()) {
            return false;
        }
        String normalized = origin.trim();
        for (String allowed : allowedOrigins) {
            if (allowed.equalsIgnoreCase(normalized)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins(trustedOrigins.toArray(new String[0]))
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowCredentials(true);
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/index.html");
        registry.addViewController("/login").setViewName("forward:/pages/login.html");
        registry.addViewController("/search").setViewName("forward:/pages/search.html");
        registry.addViewController("/compare").setViewName("forward:/pages/compare.html");
        registry.addViewController("/doctors").setViewName("forward:/pages/doctors.html");
        registry.addViewController("/cart").setViewName("forward:/pages/cart.html");
        registry.addViewController("/orders").setViewName("forward:/pages/cart.html");
        registry.addViewController("/my-health").setViewName("forward:/pages/my-health.html");
        registry.addViewController("/doctor-dashboard").setViewName("forward:/pages/doctor-dashboard.html");
        registry.addViewController("/database").setViewName("forward:/pages/database.html");
        registry.addViewController("/call").setViewName("forward:/pages/call.html");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
                .addResourceLocations(
                        "classpath:/static/",
                        "classpath:/public/",
                        "file:./public/",
                        "file:public/",
                        "file:healthkart-java/public/",
                        "file:./healthkart-java/public/",
                        "file:../public/"
                );
    }

    // =========================================================================
    // SERVLETS & WEB INTEGRATION (Jakarta HttpServlet & Filter Registration)
    // =========================================================================

    @Bean
    public ServletRegistrationBean<AuthServlet> authServletRegistration(UserDao userDao, WsTokenService wsTokenService) {
        ServletRegistrationBean<AuthServlet> reg = new ServletRegistrationBean<>(
                new AuthServlet(userDao, wsTokenService), "/servlets/auth", "/servlets/auth/*"
        );
        reg.setLoadOnStartup(1);
        reg.setName("AuthServlet");
        return reg;
    }

    @Bean
    public ServletRegistrationBean<AppointmentServlet> appointmentServletRegistration(AppointmentDao appointmentDao) {
        ServletRegistrationBean<AppointmentServlet> reg = new ServletRegistrationBean<>(
                new AppointmentServlet(appointmentDao), "/servlets/appointments", "/servlets/appointments/*"
        );
        reg.setLoadOnStartup(1);
        reg.setName("AppointmentServlet");
        return reg;
    }

    @Bean
    public ServletRegistrationBean<PrescriptionServlet> prescriptionServletRegistration(PrescriptionDao prescriptionDao) {
        ServletRegistrationBean<PrescriptionServlet> reg = new ServletRegistrationBean<>(
                new PrescriptionServlet(prescriptionDao), "/servlets/prescriptions", "/servlets/prescriptions/*"
        );
        reg.setLoadOnStartup(1);
        reg.setName("PrescriptionServlet");
        return reg;
    }

    @Bean
    public ServletRegistrationBean<MedicineCatalogServlet> medicineCatalogServletRegistration(MedicineDao medicineDao) {
        ServletRegistrationBean<MedicineCatalogServlet> reg = new ServletRegistrationBean<>(
                new MedicineCatalogServlet(medicineDao),
                "/servlets/medicines", "/servlets/medicines/*",
                "/servlets/catalog", "/servlets/catalog/*"
        );
        reg.setLoadOnStartup(1);
        reg.setName("MedicineCatalogServlet");
        return reg;
    }

    @Bean
    public ServletRegistrationBean<HealthCheckServlet> healthCheckServletRegistration() {
        ServletRegistrationBean<HealthCheckServlet> reg = new ServletRegistrationBean<>(
                new HealthCheckServlet(), "/servlets/health", "/servlets/health/*"
        );
        reg.setLoadOnStartup(1);
        reg.setName("HealthCheckServlet");
        return reg;
    }

    @Bean
    public FilterRegistrationBean<SecurityAndLoggingFilter> securityFilterRegistration() {
        FilterRegistrationBean<SecurityAndLoggingFilter> reg = new FilterRegistrationBean<>();
        reg.setFilter(new SecurityAndLoggingFilter());
        reg.addUrlPatterns("/*");
        reg.setOrder(1);
        reg.setName("SecurityAndLoggingFilter");
        return reg;
    }

    /**
     * Authenticated Socket.IO server with explicit trusted origin allowlist (never '*').
     */
    @Bean(initMethod = "start", destroyMethod = "stop")
    public SocketIOServer socketIOServer(@Value("${healthkart.socket.port:9092}") int port,
                                         WsTokenService wsTokenService) {
        Configuration config = new Configuration();
        config.setHostname("0.0.0.0");
        config.setPort(port);
        // Let EncoderHandler echo only the Origin validated by AuthorizationListener against trustedOrigins
        config.setOrigin(null);
        config.setAllowHeaders("Authorization, Content-Type");

        config.setAuthorizationListener(handshake -> authorizeHandshake(handshake, trustedOrigins, wsTokenService));
        return new SocketIOServer(config);
    }

    /**
     * Authorizes Socket.IO handshakes by validating Origin against the explicit allowlist
     * and verifying the HMAC-SHA256 authentication token before accepting the connection.
     */
    public static AuthorizationResult authorizeHandshake(HandshakeData data,
                                                         List<String> allowedOrigins,
                                                         WsTokenService wsTokenService) {
        String origin = data.getHttpHeaders().get("Origin");
        if (origin != null && !origin.isBlank() && !isOriginTrusted(origin, allowedOrigins)) {
            return AuthorizationResult.FAILED_AUTHORIZATION;
        }

        String token = extractToken(data);
        Optional<WsTokenService.TokenClaims> claimsOpt = wsTokenService.verifyToken(token);
        if (claimsOpt.isEmpty()) {
            return AuthorizationResult.FAILED_AUTHORIZATION;
        }

        WsTokenService.TokenClaims claims = claimsOpt.get();
        Map<String, Object> storeParams = new HashMap<>();
        storeParams.put("userId", claims.userId() != null ? claims.userId() : "");
        storeParams.put("email", claims.email());
        storeParams.put("role", claims.role());
        storeParams.put("doctorId", claims.doctorId() != null ? claims.doctorId() : "");
        return new AuthorizationResult(true, storeParams);
    }

    private static String extractToken(HandshakeData data) {
        String authHeader = data.getHttpHeaders().get("Authorization");
        if (authHeader != null && authHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return authHeader.substring(7).trim();
        }
        String queryToken = data.getSingleUrlParam("token");
        if (queryToken != null && !queryToken.isBlank()) {
            return queryToken.trim();
        }
        Object authObj = data.getAuthToken();
        if (authObj instanceof String s && !s.isBlank()) {
            return s.trim();
        }
        if (authObj instanceof Map<?, ?> map && map.get("token") != null) {
            return String.valueOf(map.get("token")).trim();
        }
        return null;
    }

    @RestController
    static class RedirectController {
        @GetMapping("/pages/index.html")
        ResponseEntity<Void> legacyIndex() {
            return ResponseEntity.status(HttpStatus.MOVED_PERMANENTLY)
                    .header(HttpHeaders.LOCATION, "/index.html").build();
        }
    }
}
