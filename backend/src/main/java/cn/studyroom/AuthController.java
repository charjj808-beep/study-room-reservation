package cn.studyroom;

import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    record Identity(long id, String username, String displayName, Role role) {
        static Identity of(Account account) {
            return new Identity(account.id, account.username, account.displayName, account.role);
        }
    }

    record Csrf(String headerName, String token) {}

    private final Accounts accounts;

    AuthController(Accounts accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/csrf")
    Csrf csrf(CsrfToken token) {
        return new Csrf(token.getHeaderName(), token.getToken());
    }

    @GetMapping("/me")
    Identity me(Authentication authentication) {
        return accounts.findByUsername(authentication.getName()).map(Identity::of).orElseThrow();
    }
}
