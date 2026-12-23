package dk.ek.auction.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.graphql.test.tester.HttpGraphQlTester;

// SQL-filerne, som API'et kører ved opstart: eget schema, intet i public, og sikre at køre igen
class DatabaseInitializationTest extends IntegrationTestBase {

    // API'et opretter kun tabeller i sit eget schema og aldrig i public
    @Test
    @DisplayName("Tabellerne ligger i schemaet graphql, og public er tomt")
    void tablesAreCreatedInGraphqlSchemaOnly() {
        List<String> graphqlTables = findTableNames("graphql");
        List<String> publicTables = findTableNames("public");

        assertThat(graphqlTables).containsExactly(
                "access_tokens", "auctions", "seller_reviews", "sellers", "users", "watchlist_entries");
        assertThat(publicTables).isEmpty();
    }

    // Seed-data har de rækker, som README og Postman-testene regner med
    @Test
    @DisplayName("Seed-data: 4 brugere, 4 sælgere, 4 auktioner, 4 anmeldelser og 3 rækker på watchlists")
    void seedDataIsInserted() {
        assertThat(countRows("users")).isEqualTo(4);
        assertThat(countRows("sellers")).isEqualTo(4);
        assertThat(countRows("auctions")).isEqualTo(4);
        assertThat(countRows("seller_reviews")).isEqualTo(4);
        assertThat(countRows("watchlist_entries")).isEqualTo(3);
        assertThat(countRows("access_tokens")).isZero();
    }

    // En genstart kører SQL-filerne igen. Det må hverken lave dubletter, slette nye rækker
    // eller sætte en auktion tilbage på en watchlist, som brugeren har fjernet den fra
    @Test
    @DisplayName("SQL-filerne kan køres igen uden at ændre data")
    void runningScriptsAgainKeepsExistingData() {
        HttpGraphQlTester annaTester = graphQlTesterForAnna();
        annaTester.document("mutation { addToWatchlist(auctionId: 1) { addedAt } }").executeAndVerify();
        annaTester.document("mutation { removeFromWatchlist(auctionId: 2) }").executeAndVerify();
        annaTester.document("""
                mutation { createSellerReview(input: {sellerId: 4, rating: 5, comment: "Fint ur"}) { id } }""")
                .executeAndVerify();

        runDatabaseScripts();

        assertThat(countRows("users")).isEqualTo(4);
        assertThat(countRows("sellers")).isEqualTo(4);
        assertThat(countRows("auctions")).isEqualTo(4);
        assertThat(countRows("seller_reviews")).isEqualTo(5);
        assertThat(countRows("access_tokens")).isEqualTo(1);
        annaTester.document("{ me { watchlist { auction { id } } } }")
                .execute()
                .path("me.watchlist[*].auction.id").entityList(String.class).containsExactly("1");
        graphQlTesterForBo().document("""
                mutation { createSellerReview(input: {sellerId: 4, rating: 4, comment: "Går præcist"}) { id } }""")
                .execute()
                .path("createSellerReview.id").entity(String.class).isEqualTo("6");
    }

    // Finder navnene på tabellerne i et schema i alfabetisk rækkefølge
    private List<String> findTableNames(String schemaName) {
        return jdbcClient.sql("SELECT tablename FROM pg_tables WHERE schemaname = :schemaName ORDER BY tablename")
                .param("schemaName", schemaName)
                .query(String.class)
                .list();
    }
}
