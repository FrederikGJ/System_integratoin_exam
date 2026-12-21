package dk.ek.auction.graphql.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Optional;

import dk.ek.auction.graphql.security.AuthenticatedUser;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

// Token-lageret. Tabellen indeholder kun SHA-256-hashen af hvert token, aldrig selve tokenet
@Repository
public class AccessTokenRepository {

    // Udløbet udregnes af databasen, så det er databasens ur, der gælder både her og når tokenet tjekkes.
    private static final String INSERT_SQL = """
            INSERT INTO access_tokens (user_id, token_hash, expires_at)
            VALUES (:userId, :tokenHash, now() + :lifetimeSeconds * interval '1 second')
            """;

    // Et token gælder kun, hvis det hverken er udløbet eller tilbagekaldt ved logout.
    private static final String FIND_ACTIVE_USER_BY_TOKEN_HASH_SQL = """
            SELECT users.id AS user_id,
                   users.username,
                   access_tokens.id AS token_id
              FROM access_tokens
              JOIN users ON users.id = access_tokens.user_id
             WHERE access_tokens.token_hash = :tokenHash
               AND access_tokens.revoked_at IS NULL
               AND access_tokens.expires_at > now()
            """;

    private static final String REVOKE_SQL = """
            UPDATE access_tokens
               SET revoked_at = now()
             WHERE id = :tokenId
               AND revoked_at IS NULL
            """;

    private final JdbcClient jdbcClient;

    // Modtager databaseklienten fra Spring
    public AccessTokenRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // Gemmer hashen af et nyt token, som udløber efter den givne levetid
    public void insert(long userId, String tokenHash, Duration lifetime) {
        jdbcClient.sql(INSERT_SQL)
                .param("userId", userId)
                .param("tokenHash", tokenHash)
                .param("lifetimeSeconds", lifetime.toSeconds())
                .update();
    }

    // Finder brugeren bag en token-hash, hvis tokenet hverken er udløbet eller tilbagekaldt
    public Optional<AuthenticatedUser> findActiveUserByTokenHash(String tokenHash) {
        return jdbcClient.sql(FIND_ACTIVE_USER_BY_TOKEN_HASH_SQL)
                .param("tokenHash", tokenHash)
                .query(this::mapAuthenticatedUser)
                .optional();
    }

    // Tilbagekalder et token, så det ikke kan bruges igen, og fortæller om det lykkedes
    public boolean revoke(long tokenId) {
        int updatedRowCount = jdbcClient.sql(REVOKE_SQL)
                .param("tokenId", tokenId)
                .update();
        return updatedRowCount == 1;
    }

    // Oversætter en række fra databasen til en indlogget bruger
    private AuthenticatedUser mapAuthenticatedUser(ResultSet resultSet, int rowNumber) throws SQLException {
        return new AuthenticatedUser(
                resultSet.getLong("user_id"),
                resultSet.getString("username"),
                resultSet.getLong("token_id"));
    }
}
