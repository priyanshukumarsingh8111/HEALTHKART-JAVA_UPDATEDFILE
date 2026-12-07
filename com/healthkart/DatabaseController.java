package com.healthkart;

import com.healthkart.model.User;
import com.healthkart.security.AuthContext;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.*;

import static com.healthkart.Util.*;

/**
 * REST Controller exposing live JDBC status, database schema inspection,
 * and multithreaded concurrency diagnostics — strictly restricted to ADMIN role.
 */
@RestController
@RequestMapping("/api/jdbc")
public class DatabaseController {

    private final com.healthkart.db.DatabaseConnectionManager connectionManager;
    private final com.healthkart.dao.AppointmentDao appointmentDao;

    public DatabaseController(com.healthkart.dao.AppointmentDao appointmentDao) {
        this.connectionManager = com.healthkart.db.DatabaseConnectionManager.getInstance();
        this.appointmentDao = appointmentDao;
    }

    @GetMapping("/status")
    public Map<String, Object> getStatus(HttpServletRequest request) {
        AuthContext.requireRole(request, "ADMIN");

        List<Map<String, Object>> tableStats = new ArrayList<>();
        String dbProduct = "SQLite 3";
        String driver = "org.sqlite.JDBC";
        boolean connected = false;
        long latencyMs = 0;

        try {
            long start = System.currentTimeMillis();
            try (java.sql.Connection conn = connectionManager.getConnection()) {
                connected = !conn.isClosed();
                java.sql.DatabaseMetaData meta = conn.getMetaData();
                dbProduct = meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion();
                driver = meta.getDriverName() + " " + meta.getDriverVersion();

                String[] tables = {"users", "doctors", "medicines", "appointments", "booked_slots", "prescriptions", "reminders", "notifications", "orders"};
                String[] daoNames = {"UserDaoImpl", "DoctorDaoImpl", "MedicineDaoImpl", "AppointmentDaoImpl", "AppointmentDaoImpl", "PrescriptionDaoImpl", "ReminderDaoImpl", "NotificationDaoImpl", "OrderDaoImpl"};

                try (java.sql.Statement stmt = conn.createStatement()) {
                    for (int i = 0; i < tables.length; i++) {
                        String t = tables[i];
                        long count = 0;
                        try (java.sql.ResultSet rs = stmt.executeQuery("SELECT count(*) FROM " + t)) {
                            if (rs.next()) count = rs.getLong(1);
                        } catch (Exception ignored) {}

                        tableStats.add(m("table", t, "count", count, "daoClass", daoNames[i]));
                    }
                }
            }
            latencyMs = System.currentTimeMillis() - start;
        } catch (Exception e) {
            return m("success", false, "error", e.getMessage());
        }

        return m(
                "success", true,
                "connected", connected,
                "latencyMs", latencyMs,
                "dbProduct", dbProduct,
                "driver", driver,
                "databaseType", connectionManager.getDatabaseType(),
                "tables", tableStats
        );
    }

    @PostMapping("/concurrency-test")
    public Map<String, Object> runConcurrencyTest(HttpServletRequest request) {
        AuthContext.requireRole(request, "ADMIN");

        final String runId = UUID.randomUUID().toString().substring(0, 8);
        final String testDate = java.time.LocalDate.now().plusDays(4).toString();
        final String testTime = "03:00 PM";
        final String docId = "rahul";
        final String testSlotKey = docId + "_" + testDate + "_" + testTime;

        try (java.sql.Connection conn = connectionManager.getConnection();
             java.sql.PreparedStatement psSlot = conn.prepareStatement("DELETE FROM booked_slots WHERE slot_key = ?");
             java.sql.PreparedStatement psApt = conn.prepareStatement("DELETE FROM appointments WHERE appointment_id LIKE 'WEB-STRESS-%'")) {
            psSlot.setString(1, testSlotKey);
            psSlot.executeUpdate();
            psApt.executeUpdate();
        } catch (Exception ignored) {}

        int threadCount = 5;
        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(threadCount);
        java.util.concurrent.CountDownLatch startSignal = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch doneSignal = new java.util.concurrent.CountDownLatch(threadCount);

        List<String> threadLogs = Collections.synchronizedList(new ArrayList<>());
        java.util.concurrent.atomic.AtomicInteger successCount = new java.util.concurrent.atomic.AtomicInteger(0);
        java.util.concurrent.atomic.AtomicInteger conflictCount = new java.util.concurrent.atomic.AtomicInteger(0);

        for (int i = 1; i <= threadCount; i++) {
            final int id = i;
            executor.submit(() -> {
                try {
                    startSignal.await();
                    threadLogs.add("[Thread-" + id + "] Attempting to book slot via synchronized JDBC transaction...");

                    com.healthkart.model.Appointment apt = new com.healthkart.model.Appointment();
                    apt.setAppointmentId("WEB-STRESS-" + runId + "-" + id);
                    apt.setDoctorId(docId);
                    apt.setDoctorName("Dr. Rahul Sharma");
                    apt.setPatientName("Concurrent Patient " + id);
                    apt.setPatientEmail("concurrent" + id + "@test.com");
                    apt.setPatientPhone("9876543210");
                    apt.setDate(testDate);
                    apt.setTime(testTime);
                    apt.setSymptoms("Web concurrency test");
                    apt.setFee(500);

                    appointmentDao.bookAppointmentWithLock(apt);
                    successCount.incrementAndGet();
                    threadLogs.add(">>> [Thread-" + id + "] SUCCESS: Acquired ReentrantLock and committed JDBC transaction!");

                } catch (com.healthkart.exception.SlotConflictException e) {
                    conflictCount.incrementAndGet();
                    threadLogs.add("    [Thread-" + id + "] REJECTED: SlotConflictException caught. Double-booking prevented!");
                } catch (Exception e) {
                    threadLogs.add("    [Thread-" + id + "] Error: " + e.getMessage());
                } finally {
                    doneSignal.countDown();
                }
            });
        }

        startSignal.countDown();

        try {
            doneSignal.await(5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {}

        executor.shutdown();

        boolean passed = (successCount.get() == 1 && conflictCount.get() == (threadCount - 1));

        return m(
                "success", true,
                "passed", passed,
                "threadsTested", threadCount,
                "successfulBookings", successCount.get(),
                "preventedConflicts", conflictCount.get(),
                "conclusion", passed ? "PASS: Exactly 1 thread booked the slot. 4 threads were rejected. Zero double-bookings!" : "FAIL: Race condition occurred.",
                "logs", threadLogs
        );
    }
}
