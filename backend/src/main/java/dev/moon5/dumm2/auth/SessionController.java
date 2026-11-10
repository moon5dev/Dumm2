package dev.moon5.dumm2.auth;

import java.security.Principal;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.provisioning.UserDetailsManager;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class SessionController {
    record Session(String username, boolean loginEnabled) {}

    private final UserDetailsManager users;

    SessionController(UserDetailsManager users) {
        this.users = users;
    }

    @GetMapping("/api/session")
    ResponseEntity<Session> session(Principal principal) {
        var session = new Session(principal == null ? null : principal.getName(), users.userExists("demo"));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(session);
    }

    @GetMapping("/api/csrf")
    ResponseEntity<CsrfToken> csrf(CsrfToken token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(token);
    }
}
