package ru.nmasalkin.list.auth;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class AuthController {
    private final Accounts accounts;

    AuthController(Accounts accounts) {
        this.accounts = accounts;
    }

    record Session(String login, String csrf) {}
    record Registration(String login, String password, boolean examples) {}

    @GetMapping("/session")
    Session session(@AuthenticationPrincipal Account account, CsrfToken token) {
        return new Session(account == null ? null : account.getUsername(), token.getToken());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    void register(@RequestBody Registration input) {
        accounts.create(input.login(), input.password(), input.examples());
    }
}
