package com.zuhlke.tradenet.chat.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

// Demo-only convenience: seeds 4 accounts sharing one password so a reviewer can log in
// and demo two-way messaging immediately instead of registering accounts by hand first.
// A shared, low-entropy password across accounts would be a real security anti-pattern
// in anything beyond a local take-home demo - see openspec design.md decision 7.
@Component
public class DataSeeder implements CommandLineRunner {

    private static final List<String> DEMO_USERNAMES = List.of("alice", "bob", "carol", "dave");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String seedPassword;

    public DataSeeder(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       @Value("${app.seed.password}") String seedPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.seedPassword = seedPassword;
    }

    @Override
    public void run(String... args) {
        // Guard on "any users exist", not "these specific demo users exist", so this
        // never re-runs and never touches real accounts once the app has real data.
        if (userRepository.count() > 0) {
            return;
        }
        String hash = passwordEncoder.encode(seedPassword);
        for (String username : DEMO_USERNAMES) {
            userRepository.save(new User(username, hash));
        }
    }
}
