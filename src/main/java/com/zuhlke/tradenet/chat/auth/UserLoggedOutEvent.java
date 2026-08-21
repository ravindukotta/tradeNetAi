package com.zuhlke.tradenet.chat.auth;

import org.springframework.context.ApplicationEvent;

// Decouples auth (this package) from the WebSocket connection registry (task 3.2, ws
// package), which doesn't exist yet at the time this is written. The registry will
// subscribe to this event and force-close the user's live sessions - auth doesn't need
// to know how that's done.
public class UserLoggedOutEvent extends ApplicationEvent {

    private final Long userId;

    public UserLoggedOutEvent(Object source, Long userId) {
        super(source);
        this.userId = userId;
    }

    public Long getUserId() {
        return userId;
    }
}
