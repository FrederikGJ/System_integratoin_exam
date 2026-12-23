package dk.ek.auction.graphql.service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

import dk.ek.auction.graphql.config.GraphqlApiProperties;
import dk.ek.auction.graphql.error.ApiException;
import dk.ek.auction.graphql.error.ErrorCode;
import dk.ek.auction.graphql.repository.AccessTokenRepository;
import dk.ek.auction.graphql.repository.UserCredentials;
import dk.ek.auction.graphql.repository.UserRepository;
import dk.ek.auction.graphql.security.AuthenticatedUser;
import dk.ek.auction.graphql.security.BearerTokens;
import dk.ek.auction.graphql.validation.InputValidator;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

// Login, logout og opslag af tokens. Flowet følger token-hærdning med hashing:
// klienten får tokenet én gang, databasen får kun SHA-256-hashen, og hvert kald hasher tokenet og slår hashen op
@Service
public class AuthenticationService {

    private static final int MAXIMUM_USERNAME_LENGTH = 50;
    // bcrypt bruger kun de første 72 bytes af et password, så længere passwords kan ikke være rigtige.
    private static final int MAXIMUM_PASSWORD_BYTE_COUNT = 72;
    // Samme besked for ukendt bruger og forkert password, så svaret ikke afslører, hvilke brugernavne der findes.
    private static final String INVALID_CREDENTIALS_MESSAGE = "Forkert brugernavn eller password";

    private final UserRepository userRepository;
    private final AccessTokenRepository accessTokenRepository;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final Duration tokenLifetime;
    private final String unknownUserPasswordHash;

    // Modtager de to repositories og indstillingerne fra Spring
    public AuthenticationService(UserRepository userRepository, AccessTokenRepository accessTokenRepository,
            GraphqlApiProperties graphqlApiProperties) {
        this.userRepository = userRepository;
        this.accessTokenRepository = accessTokenRepository;
        this.tokenLifetime = graphqlApiProperties.tokenLifetime();
        // Hash af et tilfældigt password, som ingen kender. Et login med ukendt brugernavn tjekkes mod denne hash,
        // så det tager lige så lang tid som et login med kendt brugernavn.
        this.unknownUserPasswordHash = passwordEncoder.encode(BearerTokens.generate());
    }

    // Tjekker brugernavn og password og udsteder et nyt token. Klienten får tokenet, og databasen får kun hashen
    public String login(String username, String password) {
        Optional<UserCredentials> userCredentials = findCredentials(username);
        String passwordHash = userCredentials.map(UserCredentials::passwordHash).orElse(unknownUserPasswordHash);
        boolean passwordIsCorrect = hasCheckableLength(password) && passwordEncoder.matches(password, passwordHash);
        if (userCredentials.isEmpty() || !passwordIsCorrect) {
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, INVALID_CREDENTIALS_MESSAGE);
        }
        String token = BearerTokens.generate();
        accessTokenRepository.insert(userCredentials.get().id(), BearerTokens.hash(token), tokenLifetime);
        return token;
    }

    // Finder brugeren bag tokenet i en Authorization-header. Tokenet hashes, og hashen slås op i databasen
    public Optional<AuthenticatedUser> authenticate(String authorizationHeader) {
        return BearerTokens.readFromAuthorizationHeader(authorizationHeader)
                .map(BearerTokens::hash)
                .flatMap(accessTokenRepository::findActiveUserByTokenHash);
    }

    // Tilbagekalder det token, kaldet er lavet med, så det ikke kan bruges igen
    public void logout(AuthenticatedUser authenticatedUser) {
        accessTokenRepository.revoke(authenticatedUser.tokenId());
    }

    // Slår brugeren op, hvis brugernavnet kan være et rigtigt brugernavn
    private Optional<UserCredentials> findCredentials(String username) {
        boolean usernameCanExist = !username.isEmpty()
                && username.length() <= MAXIMUM_USERNAME_LENGTH
                && !InputValidator.containsControlCharacters(username);
        return usernameCanExist ? userRepository.findCredentialsByUsername(username) : Optional.empty();
    }

    // Fortæller, om et password er kort nok til, at bcrypt ser på hele passwordet
    private boolean hasCheckableLength(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= MAXIMUM_PASSWORD_BYTE_COUNT;
    }
}
