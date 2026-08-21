package com.zuhlke.tradenet.chat.chat;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

// Single write path for messages, used by both the WebSocket handler (live send) and
// any HTTP history endpoint - see openspec design.md decision 2: every message is
// persisted before any attempt at live delivery, so acceptance never depends on the
// recipient being online, and reconnect/backfill doesn't need a separate code path.
@Service
public class MessageService {

    private final MessageRepository messageRepository;

    public MessageService(MessageRepository messageRepository) {
        this.messageRepository = messageRepository;
    }

    public record PersistResult(Long serverMessageId, Instant createdAt, boolean wasDuplicate) {
    }

    @Transactional
    public PersistResult persistAndGetId(Long senderId, Long recipientId, String body, String clientMsgId) {
        var existing = messageRepository.findBySenderIdAndClientMsgId(senderId, clientMsgId);
        if (existing.isPresent()) {
            return toDuplicateResult(existing.get());
        }
        try {
            Message saved = messageRepository.saveAndFlush(new Message(senderId, recipientId, body, clientMsgId));
            return new PersistResult(saved.getId(), saved.getCreatedAt(), false);
        } catch (DataIntegrityViolationException raceLoserConflict) {
            // Two concurrent retries of the same logical send can both pass the
            // existence check above before either commits (classic check-then-act
            // race). The unique constraint on (sender_id, client_msg_id) catches the
            // second insert; fall back to the row the other request just committed
            // instead of surfacing a 500 for what is really a harmless duplicate.
            return messageRepository.findBySenderIdAndClientMsgId(senderId, clientMsgId)
                    .map(this::toDuplicateResult)
                    .orElseThrow(() -> raceLoserConflict);
        }
    }

    private PersistResult toDuplicateResult(Message existing) {
        return new PersistResult(existing.getId(), existing.getCreatedAt(), true);
    }

    public List<Message> conversationPage(Long userA, Long userB, Long beforeId, int limit) {
        Pageable pageable = PageRequest.of(0, limit);
        List<Message> newestFirst = messageRepository.findConversationPageDesc(userA, userB, beforeId, pageable);
        Collections.reverse(newestFirst);
        return newestFirst;
    }

    public List<Message> messagesSince(Long userA, Long userB, Long sinceId) {
        return messageRepository.findConversationSince(userA, userB, sinceId);
    }
}
