package dk.ek.auction.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.graphql.test.tester.GraphQlTester;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// Beskyttelsen omkring selve endpointet: grænser for dybde og størrelse, CSRF, CORS, sikkerhedsheadere og interne fejl
class SecurityTest extends IntegrationTestBase {

    private static final String JSON = "application/json";
    private static final String SELLERS_COUNT_REQUEST = """
            {"query": "{ sellers { totalCount } }"}""";
    private static final String CONTENT_SECURITY_POLICY = "default-src 'none'; frame-ancestors 'none'; base-uri 'none'";
    private static final int HTTP_STATUS_OK = 200;
    private static final int HTTP_STATUS_FORBIDDEN = 403;
    private static final int HTTP_STATUS_METHOD_NOT_ALLOWED = 405;
    private static final int HTTP_STATUS_UNSUPPORTED_MEDIA_TYPE = 415;

    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final JsonMapper jsonMapper = new JsonMapper();

    // En forespørgsel med dybde 8 er præcis på grænsen og bliver udført
    @Test
    @DisplayName("En forespørgsel med dybde 8 er tilladt")
    void queryAtMaximumDepthIsExecuted() {
        graphQlTester.document("""
                { auctions { edges { node { seller { reviews { seller { reviews { rating } } } } } } } }""")
                .execute()
                .path("auctions.edges[0].node.seller.reviews[0].seller.reviews[*].rating")
                .entityList(Integer.class).containsExactly(5, 4);
    }

    // N14: typerne peger på hinanden i ring, så uden en grænse kunne en forespørgsel blive vilkårligt dyb
    @Test
    @DisplayName("N14: en forespørgsel med dybde 9 giver QUERY_TOO_COMPLEX")
    void tooDeepQueryIsRejected() {
        GraphQlTester.Response response = graphQlTester.document("""
                { auctions { edges { node { seller { reviews { seller { reviews { seller { name } } } } } } } } }""")
                .execute();

        assertErrorCode(response, "QUERY_TOO_COMPLEX");
    }

    // N14: det samme felt gentaget med aliaser tæller med hver gang. 51 aliaser med to felter er 102 felter
    @Test
    @DisplayName("N14: en forespørgsel med 102 felter lavet med aliaser giver QUERY_TOO_COMPLEX")
    void aliasInflatedQueryIsRejected() {
        GraphQlTester.Response response = graphQlTester.document(buildAliasQuery(51)).execute();

        assertErrorCode(response, "QUERY_TOO_COMPLEX");
    }

    // 50 aliaser med to felter er præcis 100 felter og bliver udført
    @Test
    @DisplayName("En forespørgsel med præcis 100 felter er tilladt")
    void queryAtMaximumComplexityIsExecuted() {
        graphQlTester.document(buildAliasQuery(50))
                .execute()
                .path("seller49.name").entity(String.class).isEqualTo("Retro Møbler");
    }

    // En for stor forespørgsel stoppes, før noget felt udføres. Derfor bliver ingen af mutationerne gennemført
    @Test
    @DisplayName("N14: en for stor mutation ændrer ingenting")
    void rejectedMutationChangesNothing() {
        StringBuilder mutation = new StringBuilder("mutation {");
        for (int number = 0; number < 101; number++) {
            mutation.append(" remove").append(number).append(": removeFromWatchlist(auctionId: 2)");
        }
        mutation.append(" }");

        GraphQlTester.Response response = graphQlTesterForAnna().document(mutation.toString()).execute();

        assertErrorCode(response, "QUERY_TOO_COMPLEX");
        assertThat(countRows("watchlist_entries")).isEqualTo(3);
    }

    // GraphiQL og Postman henter skemaet med en dyb introspektion. Den tælles ikke med i grænserne
    @Test
    @DisplayName("Introspektion af skemaet er tilladt, selv om forespørgslen er dybere end 8")
    void deepIntrospectionQueryIsAllowed() {
        graphQlTester.document("""
                {
                    __schema {
                        queryType { name }
                        types { fields { type { ofType { ofType { ofType { ofType { ofType { name } } } } } } } }
                    }
                }""")
                .execute()
                .path("__schema.queryType.name").entity(String.class).isEqualTo("Query");
    }

    // Grænsen kan ikke omgås ved at lægge et introspektionsfelt ved siden af en for dyb forespørgsel
    @Test
    @DisplayName("En for dyb forespørgsel afvises, også når den står sammen med introspektion")
    void tooDeepQueryNextToIntrospectionIsRejected() {
        GraphQlTester.Response response = graphQlTester.document("""
                {
                    __schema { queryType { name } }
                    auctions { edges { node { seller { reviews { seller { reviews { seller { name } } } } } } } }
                }""").execute();

        assertErrorCode(response, "QUERY_TOO_COMPLEX");
    }

    // N15: en HTML-formular på en fremmed side kan kun sende disse content types. De bliver ikke udført (CSRF)
    @ParameterizedTest(name = "N15: POST med Content-Type {0} giver HTTP 415 og udfører ingenting")
    @ValueSource(strings = {"application/x-www-form-urlencoded", "text/plain", "multipart/form-data; boundary=x"})
    void formPostIsRejected(String formContentType) throws IOException, InterruptedException {
        String token = login("anna", ANNA_PASSWORD);
        HttpRequest request = HttpRequest.newBuilder(URI.create(graphQlEndpoint()))
                .header("Content-Type", formContentType)
                .header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString("query=mutation { removeFromWatchlist(auctionId: 2) }"))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(HTTP_STATUS_UNSUPPORTED_MEDIA_TYPE);
        assertThat(countRows("watchlist_entries")).isEqualTo(3);
    }

    // Et JSON-kald forklædt som tekst, som en formular med enctype text/plain kan sende, bliver heller ikke udført
    @Test
    @DisplayName("N15: en JSON-body sendt som text/plain giver HTTP 415")
    void jsonBodySentAsPlainTextIsRejected() throws IOException, InterruptedException {
        HttpResponse<String> response = postToGraphQl("text/plain", SELLERS_COUNT_REQUEST);

        assertThat(response.statusCode()).isEqualTo(HTTP_STATUS_UNSUPPORTED_MEDIA_TYPE);
    }

    // GET udfører ingenting, så et link eller et billede på en fremmed side kan ikke kalde API'et (CSRF)
    @Test
    @DisplayName("N15: GET med query i URL'en giver HTTP 405")
    void getRequestIsRejected() throws IOException, InterruptedException {
        URI uri = URI.create(graphQlEndpoint() + "?query=%7Bsellers%7BtotalCount%7D%7D");
        HttpRequest request = HttpRequest.newBuilder(uri).GET().build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(HTTP_STATUS_METHOD_NOT_ALLOWED);
    }

    // Svar fra /graphql er JSON og har de tre sikkerhedsheadere
    @Test
    @DisplayName("Svar fra /graphql er JSON med Content-Security-Policy, nosniff og no-store")
    void graphQlResponsesHaveSecurityHeaders() throws IOException, InterruptedException {
        HttpResponse<String> response = postToGraphQl(JSON, SELLERS_COUNT_REQUEST);

        assertThat(response.statusCode()).isEqualTo(HTTP_STATUS_OK);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                contentType -> assertThat(contentType).startsWith(JSON));
        assertThat(response.headers().firstValue("Content-Security-Policy")).hasValue(CONTENT_SECURITY_POLICY);
        assertThat(response.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
        assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
        assertThat(jsonMapper.readTree(response.body()).at("/data/sellers/totalCount").intValue()).isEqualTo(4);
    }

    // API'et bruger ingen cookies eller sessioner, så der er ingenting, en browser kan sende med af sig selv
    @Test
    @DisplayName("Svar fra /graphql sætter ingen cookies, heller ikke efter login")
    void responsesSetNoCookies() throws IOException, InterruptedException {
        HttpResponse<String> response = postToGraphQl(JSON, """
                {"query": "mutation { login(username: \\"anna\\", password: \\"hemmelig-anna\\") }"}""");

        assertThat(jsonMapper.readTree(response.body()).at("/data/login").stringValue()).hasSize(43);
        assertThat(response.headers().allValues("Set-Cookie")).isEmpty();
    }

    // GraphiQL-siden skal kunne køre sine scripts og får derfor ikke den strenge Content-Security-Policy
    @Test
    @DisplayName("/graphiql svarer med HTML uden Content-Security-Policy")
    void graphiqlPageHasNoContentSecurityPolicy() throws IOException, InterruptedException {
        URI uri = URI.create("http://localhost:" + serverPort + "/graphiql?path=/graphql");
        HttpRequest request = HttpRequest.newBuilder(uri).GET().build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(HTTP_STATUS_OK);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                contentType -> assertThat(contentType).startsWith("text/html"));
        assertThat(response.headers().firstValue("Content-Security-Policy")).isEmpty();
    }

    // CORS: en webside på whitelisten må kalde API'et med POST, JSON og Authorization-headeren
    @Test
    @DisplayName("Preflight fra en origin på whitelisten bliver godkendt")
    void preflightFromAllowedOriginIsAccepted() throws IOException, InterruptedException {
        HttpResponse<String> response = sendPreflight(ALLOWED_ORIGIN);

        assertThat(response.statusCode()).isEqualTo(HTTP_STATUS_OK);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).hasValue(ALLOWED_ORIGIN);
        assertThat(response.headers().firstValue("Access-Control-Allow-Methods")).hasValue("POST");
        assertThat(response.headers().firstValue("Access-Control-Allow-Headers")).hasValueSatisfying(
                allowedHeaders -> assertThat(allowedHeaders.toLowerCase()).contains("authorization", "content-type"));
        assertThat(response.headers().firstValue("Access-Control-Allow-Credentials")).isEmpty();
    }

    // CORS: en webside uden for whitelisten får HTTP 403 på preflight, så browseren aldrig sender selve kaldet
    @ParameterizedTest(name = "Preflight fra Origin {0} giver HTTP 403")
    @ValueSource(strings = {
            "https://evil.example", "http://auktion.example", "https://auktion.example.evil.example", "null"})
    void preflightFromForeignOriginIsRejected(String foreignOrigin) throws IOException, InterruptedException {
        HttpResponse<String> response = sendPreflight(foreignOrigin);

        assertThat(response.statusCode()).isEqualTo(HTTP_STATUS_FORBIDDEN);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
    }

    // CORS: selve kaldet fra en fremmed origin afvises også og bliver ikke udført
    @Test
    @DisplayName("POST fra en fremmed origin giver HTTP 403 og udfører ingenting")
    void postFromForeignOriginIsRejected() throws IOException, InterruptedException {
        String token = login("anna", ANNA_PASSWORD);
        HttpRequest request = HttpRequest.newBuilder(URI.create(graphQlEndpoint()))
                .header("Content-Type", JSON)
                .header("Origin", "https://evil.example")
                .header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"query": "mutation { removeFromWatchlist(auctionId: 2) }"}"""))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(HTTP_STATUS_FORBIDDEN);
        assertThat(countRows("watchlist_entries")).isEqualTo(3);
    }

    // CORS: et kald fra en origin på whitelisten bliver udført, og svaret må læses af websiden
    @Test
    @DisplayName("POST fra en origin på whitelisten bliver udført")
    void postFromAllowedOriginIsExecuted() throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(graphQlEndpoint()))
                .header("Content-Type", JSON)
                .header("Origin", ALLOWED_ORIGIN)
                .POST(HttpRequest.BodyPublishers.ofString(SELLERS_COUNT_REQUEST))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(HTTP_STATUS_OK);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).hasValue(ALLOWED_ORIGIN);
        assertThat(jsonMapper.readTree(response.body()).at("/data/sellers/totalCount").intValue()).isEqualTo(4);
    }

    // En uventet fejl på serveren, her en manglende tabel, giver kun INTERNAL_ERROR til klienten.
    // SQL-fejlen og stack tracen står i serverens log og ikke i svaret
    @Test
    @DisplayName("En databasefejl giver INTERNAL_ERROR uden SQL eller stack trace i svaret")
    void unexpectedErrorDoesNotLeakDetails() throws IOException, InterruptedException {
        jdbcClient.sql("DROP TABLE seller_reviews").update();

        HttpResponse<String> response = postToGraphQl(JSON, """
                {"query": "{ seller(id: 1) { name } }"}""");

        JsonNode error = jsonMapper.readTree(response.body()).at("/errors/0");
        assertThat(error.at("/extensions/code").stringValue()).isEqualTo("INTERNAL_ERROR");
        assertThat(error.at("/message").stringValue()).isEqualTo("Der opstod en intern fejl");
        assertThat(response.body()).doesNotContainIgnoringCase("seller_reviews")
                .doesNotContainIgnoringCase("exception")
                .doesNotContainIgnoringCase("SELECT")
                .doesNotContain("dk.ek.auction");
    }

    // Bygger en forespørgsel, hvor feltet seller hentes det givne antal gange med hver sit alias
    private static String buildAliasQuery(int aliasCount) {
        StringBuilder query = new StringBuilder("{");
        for (int number = 0; number < aliasCount; number++) {
            query.append(" seller").append(number).append(": seller(id: 1) { name }");
        }
        return query.append(" }").toString();
    }

    // Sender en POST til GraphQL-endpointet med den givne content type og body
    private HttpResponse<String> postToGraphQl(String contentType, String body) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(graphQlEndpoint()))
                .header("Content-Type", contentType)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    // Sender den preflight-forespørgsel, en browser sender, før en webside på den givne origin må kalde API'et
    private HttpResponse<String> sendPreflight(String origin) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(graphQlEndpoint()))
                .header("Origin", origin)
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "authorization, content-type")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
