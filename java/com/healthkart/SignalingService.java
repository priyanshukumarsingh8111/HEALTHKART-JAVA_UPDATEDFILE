package com.healthkart;

import com.corundumstudio.socketio.SocketIOClient;
import com.corundumstudio.socketio.SocketIOServer;
import com.healthkart.dao.AppointmentDao;
import com.healthkart.model.Appointment;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static com.healthkart.Util.m;
import static com.healthkart.Util.s;

/**
 * Authenticated Socket.IO signaling service:
 * - Enforces authenticated socket identity established during handshake
 * - Authorizes consultation room membership against AppointmentDao before joinRoom
 * - Scopes call invitations and signaling strictly to authorized rooms/users
 */
@Component
public class SignalingService {
    private final SocketIOServer io;
    private final AppointmentDao appointmentDao;

    /** roomId -> socket ids currently in it */
    private final Map<String, Set<UUID>> activeRooms = new ConcurrentHashMap<>();
    /** socket id -> rooms it is authorized and joined in */
    private final Map<UUID, Set<String>> clientRooms = new ConcurrentHashMap<>();

    public SignalingService(SocketIOServer io, AppointmentDao appointmentDao) {
        this.io = io;
        this.appointmentDao = appointmentDao;
    }

    @FunctionalInterface
    private interface Handler {
        void handle(SocketIOClient client, Map<String, Object> data);
    }

    @SuppressWarnings("unchecked")
    private void on(String event, Handler h) {
        io.addEventListener(event, Map.class, (client, data, ack) ->
                h.handle(client, data == null ? new HashMap<>() : (Map<String, Object>) data));
    }

    private void toRoomExceptSender(SocketIOClient c, String room, String event, Object payload) {
        io.getRoomOperations(room).sendEvent(event, c, payload);
    }

    private void toUser(String email, String event, Object payload) {
        if (email == null || email.isBlank()) return;
        io.getRoomOperations("user_" + email.toLowerCase().trim()).sendEvent(event, payload);
    }

    private static String clientEmail(SocketIOClient c) {
        Object val = c.get("email");
        return val != null ? String.valueOf(val).trim().toLowerCase() : null;
    }

    private static String clientRole(SocketIOClient c) {
        Object val = c.get("role");
        return val != null ? String.valueOf(val).trim().toUpperCase() : "";
    }

    private static String clientDoctorId(SocketIOClient c) {
        Object val = c.get("doctorId");
        return val != null ? String.valueOf(val).trim() : "";
    }

    private boolean isAuthorizedForAppointment(SocketIOClient c, Appointment apt) {
        if (apt == null || "CANCELLED".equalsIgnoreCase(apt.getStatus())) {
            return false;
        }
        String role = clientRole(c);
        String email = clientEmail(c);
        if (email == null) return false;

        if ("ADMIN".equals(role)) return true;
        if ("DOCTOR".equals(role)) {
            return !clientDoctorId(c).isEmpty() && clientDoctorId(c).equalsIgnoreCase(apt.getDoctorId());
        }
        return apt.getPatientEmail() != null && email.equalsIgnoreCase(apt.getPatientEmail());
    }

    private static String extractAppointmentId(String roomId, Map<String, Object> d) {
        String aptId = s(d.get("appointmentId"));
        if (aptId != null) return aptId;
        if (roomId != null && roomId.startsWith("call_")) {
            return roomId.substring(5);
        }
        return roomId;
    }

    private boolean isJoinedInRoom(SocketIOClient c, String roomId) {
        if (roomId == null) return false;
        Set<String> joined = clientRooms.get(c.getSessionId());
        return joined != null && joined.contains(roomId);
    }

    @PostConstruct
    void register() {
        io.addConnectListener(c -> {
            String email = clientEmail(c);
            if (email == null || email.isBlank()) {
                c.disconnect();
                return;
            }
            c.joinRoom("user_" + email);
            System.out.println("Authenticated socket connected: " + c.getSessionId() + " (" + email + ")");
        });

        on("register_user", (c, d) -> {
            String email = clientEmail(c);
            if (email != null && !email.isBlank()) {
                c.joinRoom("user_" + email);
            }
        });

        // Doctor initiates call to specific patient only
        on("start_doctor_call", (c, d) -> {
            String role = clientRole(c);
            if (!"DOCTOR".equals(role) && !"ADMIN".equals(role)) {
                c.sendEvent("room_error", m("error", "Only doctors can initiate consultation calls."));
                return;
            }
            String appointmentId = s(d.get("appointmentId"));
            if (appointmentId == null) return;
            Optional<Appointment> aptOpt = appointmentDao.findById(appointmentId);
            if (aptOpt.isEmpty() || !isAuthorizedForAppointment(c, aptOpt.get())) {
                c.sendEvent("room_error", m("error", "Forbidden: not authorized for this appointment."));
                return;
            }
            Appointment apt = aptOpt.get();
            Map<String, Object> payload = m(
                    "roomId", "call_" + apt.getAppointmentId(),
                    "appointmentId", apt.getAppointmentId(),
                    "doctorName", apt.getDoctorName(),
                    "patientName", apt.getPatientName(),
                    "patientEmail", apt.getPatientEmail()
            );
            toUser(apt.getPatientEmail(), "incoming_doctor_call", payload);
        });

        on("accept_doctor_call", (c, d) -> {
            String appointmentId = extractAppointmentId(s(d.get("roomId")), d);
            if (appointmentId == null) return;
            Optional<Appointment> aptOpt = appointmentDao.findById(appointmentId);
            if (aptOpt.isEmpty() || !isAuthorizedForAppointment(c, aptOpt.get())) return;
            String roomId = "call_" + appointmentId;
            io.getRoomOperations(roomId).sendEvent("doctor_call_accepted",
                    m("roomId", roomId, "appointmentId", appointmentId));
        });

        on("decline_doctor_call", (c, d) -> {
            String appointmentId = extractAppointmentId(s(d.get("roomId")), d);
            if (appointmentId == null) return;
            Optional<Appointment> aptOpt = appointmentDao.findById(appointmentId);
            if (aptOpt.isEmpty() || !isAuthorizedForAppointment(c, aptOpt.get())) return;
            String roomId = "call_" + appointmentId;
            toRoomExceptSender(c, roomId, "doctor_call_declined",
                    m("roomId", roomId, "appointmentId", appointmentId));
        });

        on("join_room", this::handleJoinRoom);

        // WebRTC signalling — relayed ONLY when sender is an authorized room member
        on("webrtc_offer", (c, d) -> relay(c, d, "webrtc_offer", m("sdp", d.get("sdp"), "senderId", c.getSessionId().toString())));
        on("webrtc_answer", (c, d) -> relay(c, d, "webrtc_answer", m("sdp", d.get("sdp"), "senderId", c.getSessionId().toString())));
        on("ice_candidate", (c, d) -> relay(c, d, "ice_candidate", m("candidate", d.get("candidate"), "senderId", c.getSessionId().toString())));

        on("in_call_chat", (c, d) -> {
            String time = s(d.get("time"));
            if (time == null) time = LocalTime.now().format(DateTimeFormatter.ofPattern("hh:mm a"));
            relay(c, d, "in_call_chat", m("message", d.get("message"), "senderName", d.get("senderName"),
                    "role", "DOCTOR".equals(clientRole(c)) ? "doctor" : "patient", "time", time));
        });

        on("in_call_prescription", (c, d) -> {
            if (!"DOCTOR".equals(clientRole(c)) && !"ADMIN".equals(clientRole(c))) {
                c.sendEvent("room_error", m("error", "Forbidden: only doctors can broadcast prescriptions."));
                return;
            }
            relay(c, d, "in_call_prescription", m("prescription", d.get("prescription")));
        });

        on("screen_share_status", (c, d) -> relay(c, d, "screen_share_status",
                m("isSharing", d.get("isSharing"), "userName", d.get("userName"))));

        on("end_call", (c, d) -> relay(c, d, "call_ended", m("senderId", c.getSessionId().toString())));

        io.addDisconnectListener(c -> {
            UUID id = c.getSessionId();
            Set<String> rooms = clientRooms.remove(id);
            if (rooms != null) {
                for (String room : rooms) {
                    Set<UUID> users = activeRooms.get(room);
                    if (users == null) continue;
                    users.remove(id);
                    if (users.isEmpty()) activeRooms.remove(room);
                    else io.getRoomOperations(room).sendEvent("peer_left", m("peerId", id.toString()));
                }
            }
        });
    }

    void handleJoinRoom(SocketIOClient c, Map<String, Object> d) {
        String roomId = s(d.get("roomId"));
        String appointmentId = extractAppointmentId(roomId, d);
        if (roomId == null || appointmentId == null) {
            c.sendEvent("room_error", m("error", "Valid consultation roomId is required."));
            return;
        }

        Optional<Appointment> aptOpt = appointmentDao.findById(appointmentId);
        if (aptOpt.isEmpty() || !isAuthorizedForAppointment(c, aptOpt.get())) {
            c.sendEvent("room_error", m("error", "Unauthorized: you are not a participant in this consultation room."));
            return;
        }

        String canonicalRoom = "call_" + aptOpt.get().getAppointmentId();
        c.joinRoom(canonicalRoom);

        Set<UUID> users = activeRooms.computeIfAbsent(canonicalRoom, k -> ConcurrentHashMap.newKeySet());
        users.add(c.getSessionId());
        clientRooms.computeIfAbsent(c.getSessionId(), k -> ConcurrentHashMap.newKeySet()).add(canonicalRoom);

        String verifiedRole = "DOCTOR".equals(clientRole(c)) ? "doctor" : "patient";
        String displayName = orStr(s(d.get("userName")), clientEmail(c));

        if (io != null) {
            toRoomExceptSender(c, canonicalRoom, "peer_joined",
                    m("peerId", c.getSessionId().toString(), "role", verifiedRole, "userName", displayName));

            if (users.size() > 1) {
                io.getRoomOperations(canonicalRoom).sendEvent("room_ready",
                        m("roomId", canonicalRoom, "totalParticipants", users.size()));
            }
        }
    }

    private void relay(SocketIOClient c, Map<String, Object> d, String event, Object payload) {
        String roomId = s(d.get("roomId"));
        if (!isJoinedInRoom(c, roomId)) {
            c.sendEvent("room_error", m("error", "Unauthorized: join the consultation room before sending events."));
            return;
        }
        toRoomExceptSender(c, roomId, event, payload);
    }

    private static String orStr(String a, String b) {
        return (a != null && !a.isBlank()) ? a : b;
    }
}
