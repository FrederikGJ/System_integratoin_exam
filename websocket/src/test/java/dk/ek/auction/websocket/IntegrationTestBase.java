package dk.ek.auction.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import tools.jackson.databind.JsonNode;

// Fælles opsætning for integrationstestene: API'et startes på en tilfældig port mod en PostgreSQL 18
// i Testcontainers, så testene aldrig rører den fælles database fra db/
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class IntegrationTestBase {

    static final String ALLOWED_ORIGIN = "https://auktion.example";

    // Samme databasenavn, bruger og password som i db/, så kun host og port afviger fra application.yml.
    // Containeren startes én gang og deles af alle testklasser.
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18")
            .withDatabaseName("auction")
            .withUsername("auction")
            .withPassword("auction");

    static {
        POSTGRES.start();
    }

    @LocalServerPort
    int serverPort;

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    DataSource dataSource;

    // Peger API'et på testdatabasen og sætter en kendt origin-whitelist
    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("POSTGRES_HOST", POSTGRES::getHost);
        registry.add("POSTGRES_PORT", POSTGRES::getFirstMappedPort);
        registry.add("bidding.allowed-origins", () -> ALLOWED_ORIGIN);
    }

    // Nulstiller schemaet før hver test på samme måde som før eksamen: DROP SCHEMA og derefter API'ets egne SQL-filer
    @BeforeEach
    void resetDatabase() {
        jdbcClient.sql("DROP SCHEMA IF EXISTS websocket CASCADE").update();
        runDatabaseScripts();
    }

    // Kører de samme to SQL-filer, som API'et kører ved opstart
    void runDatabaseScripts() {
        ResourceDatabasePopulator databasePopulator = new ResourceDatabasePopulator(
                new ClassPathResource("database/01_schema.sql"),
                new ClassPathResource("database/02_seed.sql"));
        databasePopulator.setSqlScriptEncoding("UTF-8");
        databasePopulator.execute(dataSource);
    }

    // Returnerer adressen på bud-endpointet i det API, testen har startet
    URI biddingEndpoint() {
        return URI.create("ws://localhost:" + serverPort + "/ws/v1/bidding");
    }

    // Åbner en forbindelse uden Origin-header, ligesom Postman gør
    WebSocketTestClient connect() {
        return WebSocketTestClient.connect(biddingEndpoint(), null);
    }

    // Tæller rækkerne i bids for en auktion
    long countBids(long auctionId) {
        return jdbcClient.sql("SELECT count(*) FROM bids WHERE auction_id = :auctionId")
                .param("auctionId", auctionId)
                .query(Long.class)
                .single();
    }

    // Bygger en GET_AUCTION-besked
    static String getAuctionMessage(String requestId, long auctionId) {
        return """
                {"type": "GET_AUCTION", "requestId": "%s", "auctionId": %d}""".formatted(requestId, auctionId);
    }

    // Bygger en JOIN_AUCTION-besked
    static String joinAuctionMessage(String requestId, long auctionId, long bidderId) {
        return """
                {"type": "JOIN_AUCTION", "requestId": "%s", "auctionId": %d, "bidderId": %d}"""
                .formatted(requestId, auctionId, bidderId);
    }

    // Bygger en PLACE_BID-besked
    static String placeBidMessage(String requestId, long amount) {
        return """
                {"type": "PLACE_BID", "requestId": "%s", "amount": %d}""".formatted(requestId, amount);
    }

    // Kontrollerer, at svaret er en ERROR-besked med den forventede fejlkode og det forventede requestId
    static void assertError(JsonNode reply, String expectedCode, String expectedRequestId) {
        assertThat(reply.get("type").stringValue()).isEqualTo("ERROR");
        assertThat(reply.get("code").stringValue()).isEqualTo(expectedCode);
        assertThat(reply.get("requestId").stringValue()).isEqualTo(expectedRequestId);
        assertThat(reply.get("message").stringValue()).isNotBlank();
    }
}
