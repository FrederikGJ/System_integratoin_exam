package dk.ek.auction.rest.controller;

import dk.ek.auction.rest.security.TokenRevocationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final TokenRevocationService revocationService;

    // Modtager servicen til spærring af tokens
    public AuthController(TokenRevocationService revocationService) {
        this.revocationService = revocationService;
    }

    // Logger API-klienten ud ved at spærre det anvendte token
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal Jwt token) {
        revocationService.revoke(token);
        return ResponseEntity.noContent().build();
    }
}
