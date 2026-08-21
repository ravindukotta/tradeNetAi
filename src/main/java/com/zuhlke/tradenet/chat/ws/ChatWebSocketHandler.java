package com.zuhlke.tradenet.chat.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zuhlke.tradenet.chat.auth.UserRepository;
import com.zuhlke.tradenet.chat.chat.Message;
import com.zuhlke.tradenet.chat.chat.MessageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.List;

// Raw WebSocketHandler (not Spring's STOMP/SimpMessagingTemplate layer, which would be
// a framework doing the core feature for us) - connection lifecycle, routing, and
// delivery are all implemented here on top of Spring's low-level session primitive.
// See openspec design.md decision 1.
@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(ChatWebSocketHandler.class);

    private final ConnectionRegistry connectionRegistry;
    private final MessageService messageService;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    public ChatWebSocketHandler(ConnectionRegistry connectionRegistry, MessageService messageService,
                                 UserRepository userRepository, ObjectMapper objectMapper) {
        this.connectionRegistry = connectionRegistry;
        this.messageService = messageService;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
    }

    private Long userIdOf(WebSocketSession session) {
        return (Long) session.getAttributes().get(AuthHandshakeInterceptor.USER_ID_ATTRIBUTE);
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Long userId = userIdOf(session);
        if (userId == null) {
            // Shouldn't happen - AuthHandshakeInterceptor rejects the upgrade before
            // this point - but fail closed rather than register a connection with no
            // known owner.
            closeQuietly(session, CloseStatus.POLICY_VIOLATION);
            return;
        }
        connectionRegistry.register(userId, session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Long userId = userIdOf(session);
        if (userId != null) {
            connectionRegistry.unregister(userId, session);
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        Long senderId = userIdOf(session);
        if (senderId == null) {
            closeQuietly(session, CloseStatus.POLICY_VIOLATION);
            return;
        }

        WsEnvelope envelope;
        try {
            envelope = objectMapper.readValue(message.getPayload(), WsEnvelope.class);
        } catch (IOException e) {
            connectionRegistry.sendToSession(session, WsEnvelope.error("Malformed message"));
            return;
        }

        if (envelope.type() == null) {
            connectionRegistry.sendToSession(session, WsEnvelope.error("Missing message type"));
            return;
        }

        switch (envelope.type()) {
            case "send" -> handleSend(session, senderId, envelope);
            case "backfill-request" -> handleBackfillRequest(session, senderId, envelope);
            default -> connectionRegistry.sendToSession(session, WsEnvelope.error("Unknown type: " + envelope.type()));
        }
    }

    private void handleSend(WebSocketSession session, Long senderId, WsEnvelope envelope) {
        Long recipientId = envelope.to();
        String clientMsgId = envelope.clientMsgId();
        if (recipientId == null || envelope.body() == null || clientMsgId == null) {
            connectionRegistry.sendToSession(session, WsEnvelope.error("send requires to, body, clientMsgId"));
            return;
        }
        if (!userRepository.existsById(recipientId)) {
            connectionRegistry.sendToSession(session, WsEnvelope.error("Unknown recipient: " + recipientId));
            return;
        }

        // Persist before any live push attempt (design.md decision 2): acceptance must
        // not depend on the recipient being online, and a crash between push and
        // persist must never leave the recipient having seen a message that then
        // vanishes on reload.
        MessageService.PersistResult result =
                messageService.persistAndGetId(senderId, recipientId, envelope.body(), clientMsgId);

        boolean deliveredLive = connectionRegistry.hasLiveSession(recipientId);
        // A duplicate send (client retried the same clientMsgId) must not trigger a
        // second live push - the recipient either already got it live the first time,
        // or will pick it up via backfill. Re-pushing here would violate "reconnect
        // without duplicate messages" for the case where the sender retries while the
        // recipient stayed connected throughout.
        if (deliveredLive && !result.wasDuplicate()) {
            WsEnvelope deliverEnvelope = new WsEnvelope(
                    "deliver", recipientId, senderId, null, null,
                    envelope.body(), clientMsgId, result.serverMessageId(),
                    result.createdAt().toEpochMilli(), null, null);
            connectionRegistry.sendToUser(recipientId, deliverEnvelope);
        }

        WsEnvelope ack = new WsEnvelope(
                "ack", null, senderId, null, null,
                null, clientMsgId, result.serverMessageId(),
                result.createdAt().toEpochMilli(), deliveredLive ? "DELIVERED" : "SAVED", null);
        connectionRegistry.sendToSession(session, ack);
    }

    private void handleBackfillRequest(WebSocketSession session, Long requesterId, WsEnvelope envelope) {
        Long otherUserId = envelope.conversationWith();
        if (otherUserId == null) {
            connectionRegistry.sendToSession(session, WsEnvelope.error("backfill-request requires conversationWith"));
            return;
        }
        long sinceId = envelope.sinceMessageId() == null ? 0L : envelope.sinceMessageId();

        List<Message> missed = messageService.messagesSince(requesterId, otherUserId, sinceId);
        for (Message m : missed) {
            WsEnvelope deliverEnvelope = new WsEnvelope(
                    "deliver", m.getRecipientId(), m.getSenderId(), null, null,
                    m.getBody(), m.getClientMsgId(), m.getId(),
                    m.getCreatedAt().toEpochMilli(), null, null);
            connectionRegistry.sendToSession(session, deliverEnvelope);
        }
        connectionRegistry.sendToSession(session,
                new WsEnvelope("backfill-complete", null, null, otherUserId, null, null, null, null, null, null, null));
    }

    private void closeQuietly(WebSocketSession session, CloseStatus status) {
        try {
            session.close(status);
        } catch (IOException e) {
            log.debug("Failed to close session {} with status {}", session.getId(), status, e);
        }
    }
}
