package com.healthkart;

import com.corundumstudio.socketio.SocketIOServer;
import org.springframework.stereotype.Component;

/** Realtime Socket.IO broadcaster supporting scoped user-room delivery. */
@Component
public class Realtime {
    private final SocketIOServer io;

    public Realtime(SocketIOServer io) {
        this.io = io;
    }

    public void emit(String event, Object payload) {
        io.getBroadcastOperations().sendEvent(event, payload);
    }

    /** Sends sensitive user-specific events exclusively to that authenticated user's room. */
    public void emitToUser(String email, String event, Object payload) {
        if (email == null || email.isBlank()) return;
        io.getRoomOperations("user_" + email.toLowerCase().trim()).sendEvent(event, payload);
    }
}
