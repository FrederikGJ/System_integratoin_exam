package dk.ek.auction.graphql.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;

// Laver, læser og hasher bearer-tokens. Kun hashen gemmes i databasen, så en læk af tabellen ikke giver brugbare tokens
public final class BearerTokens {

    private static final int TOKEN_BYTE_COUNT = 32;
    private static final String HASH_ALGORITHM = "SHA-256";
    private static final String AUTHORIZATION_SCHEME = "Bearer ";
    // 32 bytes i base64url uden padding er altid 43 tegn
    private static final Pattern TOKEN_PATTERN = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    // Klassen har kun statiske metoder og skal ikke oprettes
    private BearerTokens() {
    }

    // Laver et nyt token af 32 tilfældige bytes, som ikke kan gættes
    public static String generate() {
        byte[] tokenBytes = new byte[TOKEN_BYTE_COUNT];
        SECURE_RANDOM.nextBytes(tokenBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
    }

    // Udregner SHA-256 af et token som 64 hex-tegn
    public static String hash(String token) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance(HASH_ALGORITHM);
            byte[] hashBytes = messageDigest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException missingAlgorithm) {
            throw new IllegalStateException("SHA-256 findes i alle Java-udgaver", missingAlgorithm);
        }
    }

    // Læser tokenet ud af headeren "Authorization: Bearer <token>", hvis headeren findes og har den rigtige form
    public static Optional<String> readFromAuthorizationHeader(String authorizationHeader) {
        if (authorizationHeader == null
                || !authorizationHeader.regionMatches(true, 0, AUTHORIZATION_SCHEME, 0, AUTHORIZATION_SCHEME.length())) {
            return Optional.empty();
        }
        String token = authorizationHeader.substring(AUTHORIZATION_SCHEME.length()).strip();
        return TOKEN_PATTERN.matcher(token).matches() ? Optional.of(token) : Optional.empty();
    }
}
