package dk.ek.auction.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.http.HttpHeaders;

// login, logout og bearer-tokenet: hashing i databasen, udløb, tilbagekaldelse og adgang på feltniveau
class AuthenticationTest extends IntegrationTestBase {

    private static final String LOGIN_MUTATION = """
            mutation Login($username: String!, $password: String!) {
                login(username: $username, password: $password)
            }""";
    private static final String ME_QUERY = "{ me { id username } }";
    private static final String INVALID_CREDENTIALS_MESSAGE = "Forkert brugernavn eller password";

    // P3: login giver et token, og tokenet giver adgang til me
    @Test
    @DisplayName("P3: login giver et token på 43 tegn, som giver adgang til me")
    void loginReturnsTokenThatGrantsAccess() {
        String token = login("anna", ANNA_PASSWORD);

        assertThat(token).matches("[A-Za-z0-9_-]{43}");
        GraphQlTester.Response response = graphQlTesterWithToken(token).document(ME_QUERY).execute();
        response.path("me.id").entity(String.class).isEqualTo("1");
        response.path("me.username").entity(String.class).isEqualTo("anna");
    }

    // Token-hærdning: databasen indeholder SHA-256 af tokenet og ikke tokenet selv
    @Test
    @DisplayName("Databasen gemmer kun SHA-256-hashen af tokenet, ikke tokenet")
    void databaseStoresOnlyTheHashOfTheToken() {
        String token = login("anna", ANNA_PASSWORD);

        List<String> storedTokenHashes = jdbcClient.sql("SELECT token_hash FROM access_tokens")
                .query(String.class)
                .list();
        assertThat(storedTokenHashes).containsExactly(sha256AsHex(token));
        assertThat(storedTokenHashes.getFirst()).hasSize(64).isNotEqualTo(token);
        String allStoredColumns = jdbcClient.sql("SELECT access_tokens::text FROM access_tokens")
                .query(String.class)
                .single();
        assertThat(allStoredColumns).doesNotContain(token);
    }

    // Et nyt token udløber efter 60 minutter, som er standardværdien af graphql.token-lifetime
    @Test
    @DisplayName("Et nyt token udløber 60 minutter efter login")
    void newTokenExpiresAfterSixtyMinutes() {
        login("anna", ANNA_PASSWORD);

        OffsetDateTime createdAt = jdbcClient.sql("SELECT created_at FROM access_tokens")
                .query(OffsetDateTime.class).single();
        OffsetDateTime expiresAt = jdbcClient.sql("SELECT expires_at FROM access_tokens")
                .query(OffsetDateTime.class).single();
        assertThat(Duration.between(createdAt, expiresAt)).isEqualTo(Duration.ofMinutes(60));
    }

    // Hvert login giver sit eget token, så en bruger kan være logget ind fra flere enheder
    @Test
    @DisplayName("To logins giver to forskellige tokens, som begge virker")
    void everyLoginReturnsANewToken() {
        String firstToken = login("anna", ANNA_PASSWORD);
        String secondToken = login("anna", ANNA_PASSWORD);

        assertThat(firstToken).isNotEqualTo(secondToken);
        graphQlTesterWithToken(firstToken).document(ME_QUERY).executeAndVerify();
        graphQlTesterWithToken(secondToken).document(ME_QUERY).executeAndVerify();
    }

    // N1 og N2: forkert password og ukendt bruger giver præcis samme fejl, så svaret ikke afslører, om brugeren findes
    @ParameterizedTest(name = "N1/N2: login som \"{0}\" med forkert password giver INVALID_CREDENTIALS")
    @ValueSource(strings = {"anna", "findes-ikke", "ANNA", ""})
    void loginWithWrongCredentialsReturnsInvalidCredentials(String username) {
        GraphQlTester.Response response = graphQlTester.document(LOGIN_MUTATION)
                .variable("username", username)
                .variable("password", "forkert-password")
                .execute();

        response.errors().satisfy(errors -> {
            assertThat(errors).hasSize(1);
            assertThat(errors.getFirst().getExtensions()).containsEntry("code", "INVALID_CREDENTIALS");
            assertThat(errors.getFirst().getMessage()).isEqualTo(INVALID_CREDENTIALS_MESSAGE);
        });
        assertThat(countRows("access_tokens")).isZero();
    }

    // Et andet brugers password, et tomt password og et password, der er for langt til bcrypt, afvises også
    @ParameterizedTest(name = "login som anna med password \"{0}\" giver INVALID_CREDENTIALS")
    @ValueSource(strings = {"hemmelig-bo", "", " hemmelig-anna", "HEMMELIG-ANNA",
            "hemmelig-anna-hemmelig-anna-hemmelig-anna-hemmelig-anna-hemmelig-anna-hemmelig-anna"})
    void loginWithWrongPasswordReturnsInvalidCredentials(String wrongPassword) {
        GraphQlTester.Response response = graphQlTester.document(LOGIN_MUTATION)
                .variable("username", "anna")
                .variable("password", wrongPassword)
                .execute();

        assertErrorCode(response, "INVALID_CREDENTIALS");
        assertThat(countRows("access_tokens")).isZero();
    }

    // N11: SQL i brugernavnet sendes til databasen som en parameter og kan derfor ikke omgå password-tjekket
    @ParameterizedTest(name = "N11: login med brugernavnet \"{0}\" giver INVALID_CREDENTIALS")
    @ValueSource(strings = {"anna' OR '1'='1", "anna'--", "' OR 1=1 --", "anna'; DROP TABLE users; --"})
    void loginWithSqlInjectionInUsernameIsRejected(String sqlInjection) {
        GraphQlTester.Response response = graphQlTester.document(LOGIN_MUTATION)
                .variable("username", sqlInjection)
                .variable("password", ANNA_PASSWORD)
                .execute();

        assertErrorCode(response, "INVALID_CREDENTIALS");
        assertThat(countRows("users")).isEqualTo(4);
        assertThat(countRows("access_tokens")).isZero();
    }

    // P8 og N5: logout tilbagekalder tokenet, og derefter giver det ikke længere adgang
    @Test
    @DisplayName("P8/N5: logout giver true, og tokenet kan ikke bruges bagefter")
    void logoutRevokesTheToken() {
        HttpGraphQlTester annaTester = graphQlTesterForAnna();

        annaTester.document("mutation { logout }")
                .execute()
                .path("logout").entity(Boolean.class).isEqualTo(true);

        assertErrorCode(annaTester.document(ME_QUERY).execute(), "UNAUTHENTICATED");
        assertErrorCode(annaTester.document("mutation { logout }").execute(), "UNAUTHENTICATED");
        assertThat(jdbcClient.sql("SELECT count(*) FROM access_tokens WHERE revoked_at IS NOT NULL")
                .query(Long.class).single()).isEqualTo(1);
    }

    // logout gælder kun det token, kaldet er lavet med. Brugerens andre tokens og andre brugeres tokens virker stadig
    @Test
    @DisplayName("logout tilbagekalder kun det token, kaldet er lavet med")
    void logoutOnlyRevokesTheCurrentToken() {
        HttpGraphQlTester firstAnnaTester = graphQlTesterForAnna();
        HttpGraphQlTester secondAnnaTester = graphQlTesterForAnna();
        HttpGraphQlTester boTester = graphQlTesterForBo();

        firstAnnaTester.document("mutation { logout }").executeAndVerify();

        secondAnnaTester.document(ME_QUERY).execute().path("me.username").entity(String.class).isEqualTo("anna");
        boTester.document(ME_QUERY).execute().path("me.username").entity(String.class).isEqualTo("bo");
    }

    // Efter logout er resten af det samme kald heller ikke logget ind
    @Test
    @DisplayName("En mutation efter logout i samme kald giver UNAUTHENTICATED")
    void mutationAfterLogoutInSameRequestIsUnauthenticated() {
        GraphQlTester.Response response = graphQlTesterForAnna().document("""
                mutation { logout removeFromWatchlist(auctionId: 2) }""").execute();

        assertErrorCode(response, "UNAUTHENTICATED");
        assertThat(countRows("watchlist_entries")).isEqualTo(3);
    }

    // N3: alle felter, der kræver login, svarer UNAUTHENTICATED uden token, og ingenting bliver ændret
    @ParameterizedTest(name = "N3: {0} uden token giver UNAUTHENTICATED")
    @ValueSource(strings = {
            "{ me { username } }",
            "mutation { logout }",
            "mutation { addToWatchlist(auctionId: 1) { addedAt } }",
            "mutation { removeFromWatchlist(auctionId: 2) }",
            "mutation { createSellerReview(input: {sellerId: 4, rating: 5, comment: \"Fint\"}) { id } }"})
    void protectedFieldsWithoutTokenReturnUnauthenticated(String document) {
        GraphQlTester.Response response = graphQlTester.document(document).execute();

        assertErrorCode(response, "UNAUTHENTICATED");
        assertThat(countRows("watchlist_entries")).isEqualTo(3);
        assertThat(countRows("seller_reviews")).isEqualTo(4);
    }

    // N4: et token, som API'et ikke har udstedt, eller en header i en anden form giver ikke adgang
    @ParameterizedTest(name = "N4: Authorization: {0} giver UNAUTHENTICATED")
    @ValueSource(strings = {
            "Bearer AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
            "Bearer ikke-et-token",
            "Bearer ' OR '1'='1",
            "Bearer",
            "Basic YW5uYTpoZW1tZWxpZy1hbm5h",
            "hemmelig-anna"})
    void invalidAuthorizationHeaderReturnsUnauthenticated(String authorizationHeader) {
        HttpGraphQlTester testerWithInvalidHeader = graphQlTester.mutate()
                .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                .build();

        assertErrorCode(testerWithInvalidHeader.document(ME_QUERY).execute(), "UNAUTHENTICATED");
    }

    // Hashen fra databasen kan ikke bruges som token, så en læk af tabellen giver ikke adgang
    @Test
    @DisplayName("Token-hashen fra databasen kan ikke bruges som token")
    void storedHashCannotBeUsedAsToken() {
        String token = login("anna", ANNA_PASSWORD);

        assertErrorCode(graphQlTesterWithToken(sha256AsHex(token)).document(ME_QUERY).execute(), "UNAUTHENTICATED");
    }

    // N6: et udløbet token giver ikke adgang. Udløbet flyttes tilbage i tiden direkte i databasen
    @Test
    @DisplayName("N6: et udløbet token giver UNAUTHENTICATED")
    void expiredTokenReturnsUnauthenticated() {
        HttpGraphQlTester annaTester = graphQlTesterForAnna();
        annaTester.document(ME_QUERY).executeAndVerify();

        jdbcClient.sql("""
                UPDATE access_tokens
                   SET created_at = now() - interval '61 minutes',
                       expires_at = now() - interval '1 minute'
                """).update();

        assertErrorCode(annaTester.document(ME_QUERY).execute(), "UNAUTHENTICATED");
    }

    // Adgang styres på feltniveau: de åbne queries virker både uden token og med et ugyldigt token
    @Test
    @DisplayName("De åbne queries virker uden token og med et ugyldigt token")
    void publicQueriesWorkWithoutValidToken() {
        graphQlTester.document("{ sellers { totalCount } }")
                .execute()
                .path("sellers.totalCount").entity(Integer.class).isEqualTo(4);
        graphQlTesterWithToken("ugyldigt").document("{ auctions { totalCount } }")
                .execute()
                .path("auctions.totalCount").entity(Integer.class).isEqualTo(4);
    }

    // Fejlen peger på det felt, der kræver login. me er non-null i skemaet, så hele data bliver null
    @Test
    @DisplayName("Et kald uden token med sellers og me giver UNAUTHENTICATED med stien me")
    void protectedFieldFailureIsReportedWithItsPath() {
        GraphQlTester.Response response = graphQlTester.document("""
                { sellers { totalCount } me { username } }""").execute();

        response.errors().satisfy(errors -> {
            assertThat(errors).hasSize(1);
            assertThat(errors.getFirst().getExtensions()).containsEntry("code", "UNAUTHENTICATED");
            assertThat(errors.getFirst().getExtensions()).containsEntry("classification", "UNAUTHORIZED");
            assertThat(errors.getFirst().getPath()).isEqualTo("me");
        });
    }

    // Udregner SHA-256 som hex uafhængigt af API'ets egen kode
    private static String sha256AsHex(String text) {
        try {
            byte[] hashBytes = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException missingAlgorithm) {
            throw new IllegalStateException(missingAlgorithm);
        }
    }
}
