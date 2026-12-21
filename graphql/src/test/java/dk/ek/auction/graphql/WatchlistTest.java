package dk.ek.auction.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.graphql.test.tester.HttpGraphQlTester;

// Watchlisten: me { watchlist }, addToWatchlist og removeFromWatchlist for den indloggede bruger
class WatchlistTest extends IntegrationTestBase {

    private static final String MY_WATCHLIST_QUERY = """
            { me { username watchlist { addedAt auction { id title seller { name } } } } }""";
    private static final String ADD_TO_WATCHLIST_MUTATION = """
            mutation AddToWatchlist($auctionId: ID!) {
                addToWatchlist(auctionId: $auctionId) { addedAt auction { id title } }
            }""";
    private static final String REMOVE_FROM_WATCHLIST_MUTATION = """
            mutation RemoveFromWatchlist($auctionId: ID!) {
                removeFromWatchlist(auctionId: $auctionId)
            }""";

    // P4: den indloggede bruger ser sin egen watchlist med auktion og sælger
    @Test
    @DisplayName("P4: me { watchlist } giver annas watchlist fra seed-data")
    void meReturnsWatchlistOfAuthenticatedUser() {
        GraphQlTester.Response response = graphQlTesterForAnna().document(MY_WATCHLIST_QUERY).execute();

        response.path("me.username").entity(String.class).isEqualTo("anna");
        response.path("me.watchlist[*].auction.id").entityList(String.class).containsExactly("2");
        response.path("me.watchlist[0].auction.title").entity(String.class).isEqualTo("Racercykel med stålstel");
        response.path("me.watchlist[0].auction.seller.name").entity(String.class).isEqualTo("Cykelkælderen");
    }

    // Hver bruger ser kun sin egen watchlist, med den senest tilføjede auktion først
    @Test
    @DisplayName("me { watchlist } giver bos watchlist med den senest tilføjede auktion først")
    void watchlistBelongsToTheAuthenticatedUser() {
        graphQlTesterForBo().document(MY_WATCHLIST_QUERY)
                .execute()
                .path("me.watchlist[*].auction.id").entityList(String.class).containsExactly("3", "1");
    }

    // P5: en auktion sættes på watchlisten og kan læses igen
    @Test
    @DisplayName("P5: addToWatchlist sætter auktionen på den indloggede brugers watchlist")
    void addToWatchlistAddsAuction() {
        HttpGraphQlTester annaTester = graphQlTesterForAnna();

        GraphQlTester.Response response = annaTester.document(ADD_TO_WATCHLIST_MUTATION)
                .variable("auctionId", "1")
                .execute();

        response.path("addToWatchlist.auction.title").entity(String.class).isEqualTo("Teaktræsskænk fra 1960'erne");
        String addedAt = response.path("addToWatchlist.addedAt").entity(String.class).get();
        assertThat(Instant.parse(addedAt)).isBeforeOrEqualTo(Instant.now());
        annaTester.document(MY_WATCHLIST_QUERY)
                .execute()
                .path("me.watchlist[*].auction.id").entityList(String.class).containsExactly("1", "2");
    }

    // En brugers ændringer rammer kun brugerens egen watchlist
    @Test
    @DisplayName("addToWatchlist ændrer ikke andre brugeres watchlist")
    void addToWatchlistDoesNotChangeOtherUsersWatchlists() {
        graphQlTesterForAnna().document(ADD_TO_WATCHLIST_MUTATION).variable("auctionId", "4").executeAndVerify();

        graphQlTesterForBo().document(MY_WATCHLIST_QUERY)
                .execute()
                .path("me.watchlist[*].auction.id").entityList(String.class).containsExactly("3", "1");
    }

    // P7: en auktion fjernes fra watchlisten. Svaret er false, hvis den ikke stod der
    @Test
    @DisplayName("P7: removeFromWatchlist giver true første gang og false, når auktionen ikke står der mere")
    void removeFromWatchlistRemovesAuction() {
        HttpGraphQlTester annaTester = graphQlTesterForAnna();

        annaTester.document(REMOVE_FROM_WATCHLIST_MUTATION)
                .variable("auctionId", "2")
                .execute()
                .path("removeFromWatchlist").entity(Boolean.class).isEqualTo(true);

        annaTester.document(REMOVE_FROM_WATCHLIST_MUTATION)
                .variable("auctionId", "2")
                .execute()
                .path("removeFromWatchlist").entity(Boolean.class).isEqualTo(false);
        annaTester.document(MY_WATCHLIST_QUERY)
                .execute()
                .path("me.watchlist").entityList(Object.class).hasSize(0);
    }

    // En bruger kan ikke fjerne en auktion fra en anden brugers watchlist
    @Test
    @DisplayName("removeFromWatchlist fjerner ikke auktionen fra andre brugeres watchlist")
    void removeFromWatchlistOnlyAffectsOwnWatchlist() {
        graphQlTesterForAnna().document(REMOVE_FROM_WATCHLIST_MUTATION)
                .variable("auctionId", "1")
                .execute()
                .path("removeFromWatchlist").entity(Boolean.class).isEqualTo(false);

        graphQlTesterForBo().document(MY_WATCHLIST_QUERY)
                .execute()
                .path("me.watchlist[*].auction.id").entityList(String.class).containsExactly("3", "1");
    }

    // N8: en auktion, der ikke findes, kan ikke sættes på watchlisten
    @Test
    @DisplayName("N8: addToWatchlist med en auktion, der ikke findes, giver NOT_FOUND")
    void addToWatchlistWithUnknownAuctionReturnsNotFound() {
        GraphQlTester.Response response = graphQlTesterForAnna().document(ADD_TO_WATCHLIST_MUTATION)
                .variable("auctionId", "9999")
                .execute();

        assertErrorCode(response, "NOT_FOUND");
        assertThat(countRows("watchlist_entries")).isEqualTo(3);
    }

    // N9: den samme auktion kan kun stå én gang på en brugers watchlist
    @Test
    @DisplayName("N9: addToWatchlist med en auktion, der allerede står på watchlisten, giver ALREADY_EXISTS")
    void addToWatchlistTwiceReturnsAlreadyExists() {
        GraphQlTester.Response response = graphQlTesterForAnna().document(ADD_TO_WATCHLIST_MUTATION)
                .variable("auctionId", "2")
                .execute();

        assertErrorCode(response, "ALREADY_EXISTS");
        assertThat(countRows("watchlist_entries")).isEqualTo(3);
    }

    // Et auctionId, der ikke er et positivt heltal, afvises, før det når databasen. Det gælder også forsøg på SQL injection
    @ParameterizedTest(name = "addToWatchlist og removeFromWatchlist med auctionId \"{0}\" giver VALIDATION_ERROR")
    @ValueSource(strings = {"abc", "0", "-2", "2; DROP TABLE watchlist_entries", "2 OR 1=1"})
    void watchlistMutationsWithInvalidAuctionIdReturnValidationError(String invalidAuctionId) {
        HttpGraphQlTester annaTester = graphQlTesterForAnna();

        assertErrorCode(annaTester.document(ADD_TO_WATCHLIST_MUTATION)
                .variable("auctionId", invalidAuctionId).execute(), "VALIDATION_ERROR");
        assertErrorCode(annaTester.document(REMOVE_FROM_WATCHLIST_MUTATION)
                .variable("auctionId", invalidAuctionId).execute(), "VALIDATION_ERROR");
        assertThat(countRows("watchlist_entries")).isEqualTo(3);
    }
}
