package com.zuhlke.tradenet.chat.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.stereotype.Component;

// Runs as a LogoutHandler (before the session/SecurityContext are cleared), not a
// LogoutSuccessHandler (after) - we need the Authentication's principal to still be
// populated to read the user id.
@Component
public class PublishLogoutEventHandler implements LogoutHandler {

    private final ApplicationEventPublisher publisher;

    public PublishLogoutEventHandler(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof AppUserPrincipal principal) {
            publisher.publishEvent(new UserLoggedOutEvent(this, principal.getUserId()));
        }
    }
}
