package dk.ek.auction.rest.security;

import org.springframework.dao.DataAccessException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;

public class AccessTokenValidator implements OAuth2TokenValidator<Jwt> {
    private final TokenRevocationService revocationService;
    private final OAuth2AuthorizationService authorizationService;

    // Modtager de to kilder til tokenstatus
    public AccessTokenValidator(TokenRevocationService revocationService,
                                OAuth2AuthorizationService authorizationService) {
        this.revocationService = revocationService;
        this.authorizationService = authorizationService;
    }

    // Afviser ugyldige, spærrede eller ikke længere kendte tokens
    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        try {
            if (token.getExpiresAt() == null || token.getId() == null || token.getId().isBlank()
                    || token.getAudience() == null || !token.getAudience().contains("auction-rest")
                    || Long.parseLong(token.getClaimAsString("user_id")) <= 0) {
                return invalidToken();
            }
            if (revocationService.isRevoked(token.getId())) {
                return invalidToken();
            }
            OAuth2Authorization authorization = authorizationService.findByToken(
                    token.getTokenValue(), OAuth2TokenType.ACCESS_TOKEN);
            if (authorization == null || authorization.getAccessToken() == null
                    || !authorization.getAccessToken().isActive()) {
                return invalidToken();
            }
            return OAuth2TokenValidatorResult.success();
        } catch (IllegalArgumentException | DataAccessException exception) {
            return invalidToken();
        }
    }

    // Returnerer en generisk fejl uden interne oplysninger
    private OAuth2TokenValidatorResult invalidToken() {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Access token rejected", null));
    }
}
