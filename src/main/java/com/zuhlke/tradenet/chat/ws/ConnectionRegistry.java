package com.zuhlke.tradenet.chat.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

// Hand-rolled connection registry and message fan-out - this is the "core feature"
// the assignment requires be built from primitives, not a pub/sub broker library.
// See openspec design.md decision 1 and decision 4.
@Component
public class ConnectionRegistry {

    private static final Logger log = LoggerFactory.getLogger(ConnectionRegistry.class);

    private final Map<Long, Set<WebSocketSession>> sessionsByUser = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;

    public ConnectionRegistry(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void register(Long userId, WebSocketSession session) {
        sessionsByUser.computeIfAbsent(userId, id -> ConcurrentHashMap.newKeySet()).add(session);
    }

    public void unregister(Long userId, WebSocketSession session) {
        sessionsByUser.computeIfPresent(userId, (id, sessions) -> {
            sessions.remove(session);
            // Drop the empty entry rather than leaving it - otherwise sessionsByUser
            // grows by one stale empty set per user for the life of the process.
            return sessions.isEmpty() ? null : sessions;
        });
    }

    public boolean hasLiveSession(Long userId) {
        Set<WebSocketSession> sessions = sessionsByUser.get(userId);
        return sessions != null && !sessions.isEmpty();
    }

    public void sendToUser(Long userId, WsEnvelope envelope) {
        Set<WebSocketSession> sessions = sessionsByUser.get(userId);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        // Defensive copy: a concurrent disconnect mutates the live ConcurrentHashMap
        // keySet, and iterating that set directly while it's being written risks a
        // ConcurrentModificationException mid-broadcast. I've hit exactly this class of
        // bug before in a notification fan-out service under connect/disconnect churn -
        // see openspec design.md decision 4.
        for (WebSocketSession session : List.copyOf(sessions)) {
            sendToSession(session, envelope);
        }
    }

    public void sendToSession(WebSocketSession session, WsEnvelope envelope) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(envelope);
        } catch (IOException e) {
            log.error("Failed to serialize WS envelope type={}", envelope.type(), e);
            return;
        }
        // WebSocketSession#sendMessage is not thread-safe for concurrent calls on the
        // same session in the Tomcat/Jetty WebSocket containers - a live push racing a
        // concurrent backfill response on the same session can corrupt the frame
        // stream or throw. Synchronizing on the session instance serializes every send
        // to that one connection. See openspec design.md decision 4.
        synchronized (session) {
            if (!session.isOpen()) {
                return;
            }
            try {
                session.sendMessage(new TextMessage(payload));
            } catch (IOException e) {
                // Best-effort: a session that just died will be cleaned up by
                // afterConnectionClosed; nothing more to do here.
                log.debug("Send failed for session {}, likely already closed", session.getId());
            }
        }
    }

    public void closeAllSessionsForUser(Long userId) {
        Set<WebSocketSession> sessions = sessionsByUser.get(userId);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        for (WebSocketSession session : List.copyOf(sessions)) {
            try {
                session.close(CloseStatus.NORMAL.withReason("logged out"));
            } catch (IOException ignored) {
                // Closing an already-broken session is a no-op we don't need to react to.
            }
        }
    }
}
