package com.healthkart.servlet;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.healthkart.dao.AppointmentDao;
import com.healthkart.dao.AppointmentDaoImpl;
import com.healthkart.model.Appointment;
import com.healthkart.model.User;
import com.healthkart.security.AuthContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Standard Java HttpServlet handling appointment querying, scheduling, cancellation, and completion.
 * Enforces server-side session authentication, role-based authorization, and ReentrantLock concurrency.
 */
public class AppointmentServlet extends HttpServlet {

    private final AppointmentDao appointmentDao;
    private final ObjectMapper mapper;

    public AppointmentServlet() {
        this.appointmentDao = new AppointmentDaoImpl();
        this.mapper = new ObjectMapper();
    }

    public AppointmentServlet(AppointmentDao appointmentDao) {
        this.appointmentDao = appointmentDao;
        this.mapper = new ObjectMapper();
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        Optional<User> callerOpt = AuthContext.currentUser(req);
        if (callerOpt.isEmpty()) {
            AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_UNAUTHORIZED,
                    "Authentication required to access appointments.");
            return;
        }

        User caller = callerOpt.get();
        String email = req.getParameter("email");
        String doctorId = req.getParameter("doctorId");

        List<Appointment> list;
        if (AuthContext.isAdmin(caller)) {
            if (email != null && !email.isEmpty()) {
                list = appointmentDao.findByPatientEmail(email);
            } else if (doctorId != null && !doctorId.isEmpty()) {
                list = appointmentDao.findByDoctorId(doctorId);
            } else {
                list = appointmentDao.findAll();
            }
        } else if (AuthContext.isDoctor(caller)) {
            String myDocId = caller.getDoctorId() != null ? caller.getDoctorId() : "";
            if (doctorId != null && !doctorId.isEmpty() && !doctorId.equalsIgnoreCase(myDocId)) {
                AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_FORBIDDEN,
                        "Forbidden: doctors can only view their own appointments.");
                return;
            }
            if (email != null && !email.isEmpty() && !email.equalsIgnoreCase(caller.getEmail())) {
                AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_FORBIDDEN,
                        "Forbidden: cannot query arbitrary patient emails.");
                return;
            }
            list = appointmentDao.findByDoctorId(myDocId);
        } else {
            if ((doctorId != null && !doctorId.isEmpty())
                    || (email != null && !email.isEmpty() && !email.equalsIgnoreCase(caller.getEmail()))) {
                AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_FORBIDDEN,
                        "Forbidden: patients can only view their own appointments.");
                return;
            }
            list = appointmentDao.findByPatientEmail(caller.getEmail());
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("count", list.size());
        result.put("appointments", list);
        result.put("source", "AppointmentServlet (Jakarta HttpServlet)");
        AuthContext.writeServletJson(resp, mapper, HttpServletResponse.SC_OK, result);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        Optional<User> callerOpt = AuthContext.currentUser(req);
        if (callerOpt.isEmpty()) {
            AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_UNAUTHORIZED,
                    "Authentication required to modify or schedule appointments.");
            return;
        }
        User caller = callerOpt.get();
        String action = req.getParameter("action");

        if ("cancel".equalsIgnoreCase(action) || "complete".equalsIgnoreCase(action)) {
            String aptId = req.getParameter("appointmentId");
            if (aptId == null || aptId.isBlank()) {
                AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_BAD_REQUEST,
                        "appointmentId parameter is required.");
                return;
            }
            Optional<Appointment> aptOpt = appointmentDao.findById(aptId);
            if (aptOpt.isEmpty()) {
                AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_NOT_FOUND,
                        "Appointment not found.");
                return;
            }
            Appointment apt = aptOpt.get();

            if ("complete".equalsIgnoreCase(action)) {
                if (!AuthContext.isAdmin(caller)
                        && !(AuthContext.isDoctor(caller) && apt.getDoctorId().equalsIgnoreCase(caller.getDoctorId()))) {
                    AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_FORBIDDEN,
                            "Forbidden: only the assigned doctor or an admin can complete appointments.");
                    return;
                }
                apt.setStatus("COMPLETED");
                appointmentDao.update(apt);
                AuthContext.writeServletJson(resp, mapper, HttpServletResponse.SC_OK,
                        Map.of("success", true, "message", "Appointment completed via AppointmentServlet.", "appointmentId", aptId));
                return;
            }

            boolean canCancel = AuthContext.isAdmin(caller)
                    || (AuthContext.isDoctor(caller) && apt.getDoctorId().equalsIgnoreCase(caller.getDoctorId()))
                    || caller.getEmail().equalsIgnoreCase(apt.getPatientEmail());
            if (!canCancel) {
                AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_FORBIDDEN,
                        "Forbidden: you cannot cancel another user's appointment.");
                return;
            }
            appointmentDao.cancelAppointment(aptId);
            AuthContext.writeServletJson(resp, mapper, HttpServletResponse.SC_OK,
                    Map.of("success", true, "message", "Appointment cancelled via AppointmentServlet.", "appointmentId", aptId));
            return;
        }

        // Default: schedule appointment
        String doctorId = req.getParameter("doctorId");
        String date = req.getParameter("date");
        String time = req.getParameter("time");
        String patientName = req.getParameter("patientName");
        String requestedEmail = req.getParameter("patientEmail");

        if (AuthContext.isPatient(caller) && requestedEmail != null && !requestedEmail.isBlank()
                && !requestedEmail.equalsIgnoreCase(caller.getEmail())) {
            AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_FORBIDDEN,
                    "Forbidden: patients can only book appointments for their own email.");
            return;
        }

        String effectiveEmail = (AuthContext.isPatient(caller) || requestedEmail == null || requestedEmail.isBlank())
                ? caller.getEmail()
                : requestedEmail.trim().toLowerCase();
        String effectiveName = (patientName != null && !patientName.isBlank()) ? patientName : caller.getName();

        if (doctorId == null || doctorId.isBlank() || date == null || date.isBlank() || time == null || time.isBlank()) {
            AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_BAD_REQUEST,
                    "doctorId, date, and time parameters are required.");
            return;
        }

        String aptId = "HK-SRV-" + (System.currentTimeMillis() % 100000);
        Appointment apt = new Appointment();
        apt.setAppointmentId(aptId);
        apt.setDoctorId(doctorId);
        apt.setDoctorName(req.getParameter("doctorName") != null ? req.getParameter("doctorName") : "Consulting Doctor");
        apt.setPatientName(effectiveName);
        apt.setPatientEmail(effectiveEmail);
        apt.setPatientPhone(req.getParameter("patientPhone") != null ? req.getParameter("patientPhone") : "9876543210");
        apt.setDate(date);
        apt.setTime(time);
        apt.setFee(500.0);

        try {
            appointmentDao.bookAppointmentWithLock(apt);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", true);
            result.put("message", "Appointment successfully scheduled via AppointmentServlet!");
            result.put("appointmentId", aptId);
            AuthContext.writeServletJson(resp, mapper, HttpServletResponse.SC_CREATED, result);
        } catch (Exception e) {
            AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_CONFLICT, e.getMessage());
        }
    }
}
