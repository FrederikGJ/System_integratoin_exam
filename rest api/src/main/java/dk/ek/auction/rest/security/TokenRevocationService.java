package dk.ek.auction.rest.security;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.time.Instant;

@Service
public class TokenRevocationService {
    private final StringRedisTemplate redisTemplate;
    private static final String KEY_PREFIX = "rest:revoked:";

    // Modtager klienten til den uafhængige tokenstore
    public TokenRevocationService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    // Spærrer et token indtil det ikke længere kan accepteres
    public void revoke(Jwt token) {
        Duration remainingTime = Duration.between(Instant.now(), token.getExpiresAt().plusSeconds(60));
        if (!remainingTime.isNegative() && !remainingTime.isZero()) {
            redisTemplate.opsForValue().set(KEY_PREFIX + token.getId(), "1", remainingTime);
        }
    }

    // Kontrollerer om tokenets ID er spærret
    public boolean isRevoked(String tokenId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(KEY_PREFIX + tokenId));
    }
}
