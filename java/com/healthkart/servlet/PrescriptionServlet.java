package com.healthkart.servlet;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.healthkart.dao.PrescriptionDao;
import com.healthkart.dao.PrescriptionDaoImpl;
import com.healthkart.model.Prescription;
import com.healthkart.model.User;
import com.healthkart.security.AuthContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Standard Java HttpServlet managing patient prescriptions with strict RBAC:
 * - Only DOCTOR or ADMIN may issue prescriptions
 * - PATIENT may only retrieve their own prescriptions
 */
public class PrescriptionServlet extends HttpServlet {

    private final PrescriptionDao prescriptionDao;
    private final ObjectMapper mapper;

    public PrescriptionServlet() {
        this(new PrescriptionDaoImpl());
    }

    public PrescriptionServlet(PrescriptionDao prescriptionDao) {
        this.prescriptionDao = prescriptionDao;
        this.mapper = new ObjectMapper();
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        Optional<User> callerOpt = AuthContext.currentUser(req);
        if (callerOpt.isEmpty()) {
            AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_UNAUTHORIZED,
                    "Authentication required to view prescriptions.");
            return;
        }
        User caller = callerOpt.get();
        String requestedEmail = req.getParameter("email");

        List<Prescription> list;
        if (AuthContext.isAdmin(caller)) {
            list = (requestedEmail != null && !requestedEmail.isBlank())
                    ? prescriptionDao.findByPatientEmail(requestedEmail)
                    : prescriptionDao.findAll();
        } else if (AuthContext.isDoctor(caller)) {
            String myDocId = caller.getDoctorId() != null ? caller.getDoctorId() : caller.getId();
            list = prescriptionDao.findByDoctorId(myDocId);
        } else {
            if (requestedEmail != null && !requestedEmail.isBlank()
                    && !requestedEmail.equalsIgnoreCase(caller.getEmail())) {
                AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_FORBIDDEN,
                        "Forbidden: patients can only view their own prescriptions.");
                return;
            }
            list = prescriptionDao.findByPatientEmail(caller.getEmail());
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("count", list.size());
        result.put("prescriptions", list);
        result.put("source", "PrescriptionServlet (Jakarta HttpServlet)");
        AuthContext.writeServletJson(resp, mapper, HttpServletResponse.SC_OK, result);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        Optional<User> callerOpt = AuthContext.currentUser(req);
        if (callerOpt.isEmpty()) {
            AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_UNAUTHORIZED,
                    "Authentication required to issue prescriptions.");
            return;
        }
        User caller = callerOpt.get();
        if (!AuthContext.hasRole(caller, "DOCTOR", "ADMIN")) {
            AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_FORBIDDEN,
                    "Forbidden: only doctors or administrators can issue prescriptions.");
            return;
        }

        String patientName = req.getParameter("patientName");
        String patientEmail = req.getParameter("patientEmail");
        String diagnosis = req.getParameter("diagnosis");
        if (patientName == null || patientName.isBlank() || patientEmail == null || patientEmail.isBlank()
                || diagnosis == null || diagnosis.isBlank()) {
            AuthContext.sendServletError(resp, mapper, HttpServletResponse.SC_BAD_REQUEST,
                    "patientName, patientEmail, and diagnosis parameters are required.");
            return;
        }

        Prescription p = new Prescription();
        p.setId("RX-SRV-" + (System.currentTimeMillis() % 100000));
        p.setPatientName(patientName.trim());
        p.setPatientEmail(patientEmail.trim().toLowerCase());
        p.setDoctorId(AuthContext.isDoctor(caller) && caller.getDoctorId() != null ? caller.getDoctorId() : caller.getId());
        p.setDoctorName(caller.getName());
        p.setAppointmentId(req.getParameter("appointmentId") != null ? req.getParameter("appointmentId") : "");
        p.setDiagnosis(diagnosis.trim());
        p.setNotes(req.getParameter("notes") != null ? req.getParameter("notes") : "");
        p.setMedicinesJson(req.getParameter("medicinesJson") != null ? req.getParameter("medicinesJson") : "[]");
        p.setCreatedAt(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));

        prescriptionDao.save(p);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "Prescription issued via PrescriptionServlet.");
        result.put("prescription", p);
        AuthContext.writeServletJson(resp, mapper, HttpServletResponse.SC_CREATED, result);
    }
}
