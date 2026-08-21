package com.zuhlke.tradenet.chat.chat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

// Unique constraint on (sender_id, client_msg_id) backs the idempotent-send guarantee:
// a client that retries a send (e.g. it never saw the ack before reconnecting) must not
// create a second message - see openspec design.md decision 3 / MessageService.
@Entity
@Table(name = "messages",
        uniqueConstraints = @UniqueConstraint(name = "uk_sender_client_msg", columnNames = {"sender_id", "client_msg_id"}),
        indexes = {
                @Index(name = "idx_messages_sender_recipient", columnList = "sender_id, recipient_id"),
                @Index(name = "idx_messages_recipient_sender", columnList = "recipient_id, sender_id")
        })
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sender_id", nullable = false)
    private Long senderId;

    @Column(name = "recipient_id", nullable = false)
    private Long recipientId;

    @Column(nullable = false, length = 4000)
    private String body;

    @Column(name = "client_msg_id", nullable = false)
    private String clientMsgId;

    // Ordering within a conversation is defined by this DB-assigned id, not by any
    // client-supplied timestamp - client clocks can't be trusted to agree with each
    // other or with the server. See openspec design.md risk on clock skew.
    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Message() {
        // JPA
    }

    public Message(Long senderId, Long recipientId, String body, String clientMsgId) {
        this.senderId = senderId;
        this.recipientId = recipientId;
        this.body = body;
        this.clientMsgId = clientMsgId;
    }

    public Long getId() {
        return id;
    }

    public Long getSenderId() {
        return senderId;
    }

    public Long getRecipientId() {
        return recipientId;
    }

    public String getBody() {
        return body;
    }

    public String getClientMsgId() {
        return clientMsgId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
