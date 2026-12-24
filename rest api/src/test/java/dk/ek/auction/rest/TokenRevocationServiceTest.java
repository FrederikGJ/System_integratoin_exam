package dk.ek.auction.rest;

import dk.ek.auction.rest.security.TokenRevocationService;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.oauth2.jwt.Jwt;
import java.time.Duration;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TokenRevocationServiceTest {
    // Kontrollerer at tokenets ID spærres med en begrænset levetid
    @Test
    @SuppressWarnings("unchecked")
    void recordsRevocation() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        TokenRevocationService revocationService = new TokenRevocationService(redisTemplate);
        Jwt token = Jwt.withTokenValue("example").header("alg", "RS256").jti("token-id")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(120)).build();
        revocationService.revoke(token);
        verify(valueOperations).set(eq("rest:revoked:token-id"), eq("1"), any(Duration.class));
        when(redisTemplate.hasKey("rest:revoked:token-id")).thenReturn(true);
        assertTrue(revocationService.isRevoked("token-id"));
    }
}
