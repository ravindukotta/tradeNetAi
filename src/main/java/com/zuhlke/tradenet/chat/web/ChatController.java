package com.zuhlke.tradenet.chat.web;

import com.zuhlke.tradenet.chat.auth.AppUserPrincipal;
import com.zuhlke.tradenet.chat.auth.UserRepository;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Comparator;
import java.util.List;

@Controller
public class ChatController {

    private final UserRepository userRepository;

    public ChatController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public record UserSummary(Long id, String username) {
    }

    // Conversation selection is a plain query param + full page render rather than a
    // client-side router - for a two-screen MVP that's simpler and just as testable,
    // and it means the initial conversation load never needs a second round trip.
    @GetMapping("/chat")
    public String chat(@RequestParam(required = false) Long with,
                        @AuthenticationPrincipal AppUserPrincipal principal,
                        Model model) {
        Long myId = principal.getUserId();

        List<UserSummary> others = userRepository.findAll().stream()
                .filter(u -> !u.getId().equals(myId))
                .map(u -> new UserSummary(u.getId(), u.getUsername()))
                .sorted(Comparator.comparing(UserSummary::username))
                .toList();

        boolean validSelection = with != null && others.stream().anyMatch(o -> o.id().equals(with));

        model.addAttribute("others", others);
        model.addAttribute("myId", myId);
        model.addAttribute("myUsername", principal.getUsername());
        model.addAttribute("activeWith", validSelection ? with : null);
        return "chat";
    }
}
