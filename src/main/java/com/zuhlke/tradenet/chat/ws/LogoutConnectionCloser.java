package com.zuhlke.tradenet.chat.ws;

import com.zuhlke.tradenet.chat.auth.UserLoggedOutEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// Closes the fan-out loop opened in auth.PublishLogoutEventHandler: the auth package
// doesn't know about WebSocket sessions, and this package doesn't need to know how
// logout is triggered. See auth.UserLoggedOutEvent.
@Component
public class LogoutConnectionCloser {

    private final ConnectionRegistry connectionRegistry;

    public LogoutConnectionCloser(ConnectionRegistry connectionRegistry) {
        this.connectionRegistry = connectionRegistry;
    }

    @EventListener
    public void onUserLoggedOut(UserLoggedOutEvent event) {
        connectionRegistry.closeAllSessionsForUser(event.getUserId());
    }
}
