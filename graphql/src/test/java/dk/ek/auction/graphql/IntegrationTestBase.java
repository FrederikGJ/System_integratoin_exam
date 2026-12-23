package dk.ek.auction.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

// Fælles opsætning for integrationstestene: API'et startes på en tilfældig port mod en PostgreSQL 18
// i Testcontainers, så testene aldrig rører den fælles database fra db/
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class IntegrationTestBase {

    static final String ALLOWED_ORIGIN = "https://auktion.example";
    static final String ANNA_PASSWORD = "hemmelig-anna";
    static final String BO_PASSWORD = "hemmelig-bo";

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

    // En klient uden token, som de åbne queries og login kan kaldes med
    HttpGraphQlTester graphQlTester;

    // Peger API'et på testdatabasen og sætter en kendt origin-whitelist
    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("POSTGRES_HOST", POSTGRES::getHost);
        registry.add("POSTGRES_PORT", POSTGRES::getFirstMappedPort);
        registry.add("graphql.allowed-origins", () -> ALLOWED_ORIGIN);
    }

    // Nulstiller schemaet før hver test på samme måde som før eksamen: DROP SCHEMA og derefter API'ets egne SQL-filer
    @BeforeEach
    void resetDatabase() {
        jdbcClient.sql("DROP SCHEMA IF EXISTS graphql CASCADE").update();
        runDatabaseScripts();
    }

    // Opretter klienten uden token mod det API, testen har startet
    @BeforeEach
    void createGraphQlTester() {
        WebTestClient webTestClient = WebTestClient.bindToServer().baseUrl(graphQlEndpoint()).build();
        graphQlTester = HttpGraphQlTester.create(webTestClient);
    }

    // Kører de samme to SQL-filer, som API'et kører ved opstart
    void runDatabaseScripts() {
        ResourceDatabasePopulator databasePopulator = new ResourceDatabasePopulator(
                new ClassPathResource("database/01_schema.sql"),
                new ClassPathResource("database/02_seed.sql"));
        databasePopulator.setSqlScriptEncoding("UTF-8");
        databasePopulator.execute(dataSource);
    }

    // Returnerer adressen på GraphQL-endpointet i det API, testen har startet
    String graphQlEndpoint() {
        return "http://localhost:" + serverPort + "/graphql";
    }

    // Logger ind med mutationen login og returnerer tokenet
    String login(String username, String password) {
        return graphQlTester.document("""
                        mutation Login($username: String!, $password: String!) {
                            login(username: $username, password: $password)
                        }""")
                .variable("username", username)
                .variable("password", password)
                .execute()
                .path("login").entity(String.class).get();
    }

    // Laver en klient, der sender det givne token i headeren Authorization: Bearer <token>
    HttpGraphQlTester graphQlTesterWithToken(String token) {
        return graphQlTester.mutate()
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .build();
    }

    // Logger ind som anna og returnerer en klient med annas token
    HttpGraphQlTester graphQlTesterForAnna() {
        return graphQlTesterWithToken(login("anna", ANNA_PASSWORD));
    }

    // Logger ind som bo og returnerer en klient med bos token
    HttpGraphQlTester graphQlTesterForBo() {
        return graphQlTesterWithToken(login("bo", BO_PASSWORD));
    }

    // Tæller rækkerne i en af API'ets tabeller. Tabelnavnet kommer fra testkoden og aldrig fra en klient
    long countRows(String tableName) {
        return jdbcClient.sql("SELECT count(*) FROM " + tableName).query(Long.class).single();
    }

    // Kontrollerer, at svaret har præcis én fejl med den forventede kode i extensions.code og en besked til klienten
    static void assertErrorCode(GraphQlTester.Response response, String expectedCode) {
        response.errors().satisfy(errors -> {
            assertThat(errors).hasSize(1);
            assertThat(errors.getFirst().getExtensions()).containsEntry("code", expectedCode);
            assertThat(errors.getFirst().getMessage()).isNotBlank();
        });
    }
}
