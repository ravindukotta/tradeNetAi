package com.zuhlke.tradenet.chat.ws;

import com.zuhlke.tradenet.chat.auth.AppUserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

// Copies the authenticated user's id from the HTTP session (already established by
// Spring Security's normal login flow) into the WebSocket session attributes at
// handshake time. The handler never trusts anything the client claims about its own
// identity over the socket - the sender of every message is this id, not a field in
// the client's JSON payload. See openspec design.md decision 5.
//
// In practice SecurityConfig's anyRequest().authenticated() already rejects an
// unauthenticated handshake before this runs (the servlet filter chain processes the
// WS upgrade GET like any other request); the check here is defense-in-depth for that
// invariant, not the only thing enforcing it.
@Component
public class AuthHandshakeInterceptor implements HandshakeInterceptor {

    static final String USER_ID_ATTRIBUTE = "userId";

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                    WebSocketHandler wsHandler, Map<String, Object> attributes) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AppUserPrincipal principal)) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        attributes.put(USER_ID_ATTRIBUTE, principal.getUserId());
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                WebSocketHandler wsHandler, Exception exception) {
        // no-op
    }
}
