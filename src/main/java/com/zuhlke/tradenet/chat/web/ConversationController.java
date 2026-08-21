package com.zuhlke.tradenet.chat.web;

import com.zuhlke.tradenet.chat.auth.AppUserPrincipal;
import com.zuhlke.tradenet.chat.chat.Message;
import com.zuhlke.tradenet.chat.chat.MessageService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/conversations")
public class ConversationController {

    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 200;

    private final MessageService messageService;

    public ConversationController(MessageService messageService) {
        this.messageService = messageService;
    }

    public record MessageDto(Long id, Long senderId, Long recipientId, String body, Instant createdAt) {
        static MessageDto from(Message m) {
            return new MessageDto(m.getId(), m.getSenderId(), m.getRecipientId(), m.getBody(), m.getCreatedAt());
        }
    }

    // Used for the initial page load of a conversation; the client switches to the
    // live WebSocket (plus backfill-request on reconnect) for anything after this.
    @GetMapping("/{otherUserId}/messages")
    public List<MessageDto> getMessages(@PathVariable Long otherUserId,
                                         @RequestParam(required = false) Long before,
                                         @RequestParam(required = false) Integer limit,
                                         @AuthenticationPrincipal AppUserPrincipal principal) {
        int cappedLimit = Math.min(Math.max(limit == null ? DEFAULT_LIMIT : limit, 1), MAX_LIMIT);
        return messageService.conversationPage(principal.getUserId(), otherUserId, before, cappedLimit).stream()
                .map(MessageDto::from)
                .toList();
    }
}
