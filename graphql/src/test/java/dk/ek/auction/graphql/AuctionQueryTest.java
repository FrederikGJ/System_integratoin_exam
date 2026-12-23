package dk.ek.auction.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.graphql.test.tester.GraphQlTester;

// Den åbne query auctions: søgning, cursor-pagination og auktionens sælger
class AuctionQueryTest extends IntegrationTestBase {

    private static final String AUCTIONS_PAGE_QUERY = """
            query AuctionsPage($search: String, $first: Int, $after: String) {
                auctions(search: $search, first: $first, after: $after) {
                    totalCount
                    pageInfo { hasNextPage endCursor }
                    edges { cursor node { id title startingPrice endsAt seller { id name averageRating } } }
                }
            }""";

    // Hver auktion kommer med sin sælger, og sælgerens gennemsnit er med
    @Test
    @DisplayName("auctions giver alle auktioner med titel, startpris, sluttidspunkt og sælger")
    void auctionsReturnsAuctionsWithSeller() {
        GraphQlTester.Response response = graphQlTester.document(AUCTIONS_PAGE_QUERY).execute();

        response.path("auctions.totalCount").entity(Integer.class).isEqualTo(4);
        response.path("auctions.edges[*].node.title").entityList(String.class).containsExactly(
                "Teaktræsskænk fra 1960'erne",
                "Racercykel med stålstel",
                "Signeret litografi",
                "Mekanisk armbåndsur fra 1970'erne");
        response.path("auctions.edges[*].node.seller.name").entityList(String.class).containsExactly(
                "Retro Møbler", "Cykelkælderen", "Galleri Nord", "Urmager Holm");
        response.path("auctions.edges[0].node.startingPrice").entity(Integer.class).isEqualTo(100000);
        response.path("auctions.edges[0].node.seller.averageRating").entity(Double.class).isEqualTo(4.5);
    }

    // Tidspunkter sendes som tekst i ISO 8601, og seed-auktionerne slutter ude i fremtiden
    @Test
    @DisplayName("endsAt er et tidspunkt i ISO 8601")
    void endsAtIsAnIsoTimestamp() {
        String endsAt = graphQlTester.document(AUCTIONS_PAGE_QUERY)
                .variable("first", 1)
                .execute()
                .path("auctions.edges[0].node.endsAt").entity(String.class).get();

        assertThat(Instant.parse(endsAt)).isAfter(Instant.now());
    }

    // Søgningen matcher titlen uden hensyn til store og små bogstaver
    @Test
    @DisplayName("auctions med søgning finder auktioner ud fra titlen")
    void auctionsSupportsSearch() {
        GraphQlTester.Response response = graphQlTester.document(AUCTIONS_PAGE_QUERY)
                .variable("search", "RACERCYKEL")
                .execute();

        response.path("auctions.totalCount").entity(Integer.class).isEqualTo(1);
        response.path("auctions.edges[*].node.id").entityList(String.class).containsExactly("2");
    }

    // Side 2 hentes med endCursor fra side 1 og indeholder resten af auktionerne
    @Test
    @DisplayName("auctions med first og after bladrer gennem auktionerne")
    void auctionsSupportsCursorPagination() {
        GraphQlTester.Response firstPage = graphQlTester.document(AUCTIONS_PAGE_QUERY)
                .variable("first", 3)
                .execute();

        firstPage.path("auctions.edges[*].node.id").entityList(String.class).containsExactly("1", "2", "3");
        firstPage.path("auctions.pageInfo.hasNextPage").entity(Boolean.class).isEqualTo(true);
        String endCursor = firstPage.path("auctions.pageInfo.endCursor").entity(String.class).get();

        GraphQlTester.Response secondPage = graphQlTester.document(AUCTIONS_PAGE_QUERY)
                .variable("first", 3)
                .variable("after", endCursor)
                .execute();

        secondPage.path("auctions.edges[*].node.id").entityList(String.class).containsExactly("4");
        secondPage.path("auctions.pageInfo.hasNextPage").entity(Boolean.class).isEqualTo(false);
        secondPage.path("auctions.totalCount").entity(Integer.class).isEqualTo(4);
    }

    // Reglerne for first er de samme som i sellers
    @Test
    @DisplayName("auctions(first: 101) giver VALIDATION_ERROR")
    void auctionsWithFirstAboveLimitReturnsValidationError() {
        GraphQlTester.Response response = graphQlTester.document(AUCTIONS_PAGE_QUERY)
                .variable("first", 101)
                .execute();

        assertErrorCode(response, "VALIDATION_ERROR");
    }
}
