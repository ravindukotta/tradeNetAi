package com.zuhlke.tradenet.chat.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

// Self-registration is intentionally not offered - the app is meant to be run with
// only the seeded demo accounts (see auth.DataSeeder). This controller just serves the
// login page; Spring Security's default filter handles the POST /login submission.
@Controller
public class AuthController {

    @GetMapping("/login")
    public String showLoginForm() {
        return "login";
    }
}
