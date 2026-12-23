package dk.ek.auction.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.graphql.test.tester.GraphQlTester;

// De åbne queries sellers og seller: søgning, cursor-pagination, anmeldelser og ugyldigt input
class SellerQueryTest extends IntegrationTestBase {

    private static final String SELLERS_PAGE_QUERY = """
            query SellersPage($search: String, $first: Int, $after: String) {
                sellers(search: $search, first: $first, after: $after) {
                    totalCount
                    pageInfo { hasNextPage endCursor }
                    edges { cursor node { id name } }
                }
            }""";

    // P1: søgning og pagination virker sammen. Side 2 hentes med endCursor fra side 1
    @Test
    @DisplayName("P1: sellers med søgning giver side 1, og endCursor giver side 2")
    void sellersSupportsSearchAndCursorPagination() {
        GraphQlTester.Response firstPage = graphQlTester.document(SELLERS_PAGE_QUERY)
                .variable("search", "ST")
                .variable("first", 2)
                .execute();

        firstPage.path("sellers.totalCount").entity(Integer.class).isEqualTo(3);
        firstPage.path("sellers.edges[*].node.name").entityList(String.class)
                .containsExactly("Retro Møbler", "Cykelkælderen");
        firstPage.path("sellers.pageInfo.hasNextPage").entity(Boolean.class).isEqualTo(true);
        String endCursor = firstPage.path("sellers.pageInfo.endCursor").entity(String.class).get();
        firstPage.path("sellers.edges[1].cursor").entity(String.class).isEqualTo(endCursor);

        GraphQlTester.Response secondPage = graphQlTester.document(SELLERS_PAGE_QUERY)
                .variable("search", "ST")
                .variable("first", 2)
                .variable("after", endCursor)
                .execute();

        secondPage.path("sellers.totalCount").entity(Integer.class).isEqualTo(3);
        secondPage.path("sellers.edges[*].node.name").entityList(String.class).containsExactly("Galleri Nord");
        secondPage.path("sellers.pageInfo.hasNextPage").entity(Boolean.class).isEqualTo(false);
    }

    // Uden argumenter bruges standardværdien first = 10, så alle fire sælgere kommer med på én side
    @Test
    @DisplayName("sellers uden argumenter giver alle fire sælgere i id-rækkefølge")
    void sellersWithoutArgumentsReturnsAllSellers() {
        GraphQlTester.Response response = graphQlTester.document("""
                { sellers { totalCount pageInfo { hasNextPage } edges { node { id } } } }""").execute();

        response.path("sellers.totalCount").entity(Integer.class).isEqualTo(4);
        response.path("sellers.edges[*].node.id").entityList(String.class).containsExactly("1", "2", "3", "4");
        response.path("sellers.pageInfo.hasNextPage").entity(Boolean.class).isEqualTo(false);
    }

    // En søgning uden resultater giver en tom side med endCursor null og ingen fejl
    @Test
    @DisplayName("sellers med en søgning uden resultater giver en tom side")
    void sellersWithSearchWithoutMatchesReturnsEmptyPage() {
        GraphQlTester.Response response = graphQlTester.document(SELLERS_PAGE_QUERY)
                .variable("search", "findes ikke")
                .execute();

        response.path("sellers.totalCount").entity(Integer.class).isEqualTo(0);
        response.path("sellers.edges").entityList(Object.class).hasSize(0);
        response.path("sellers.pageInfo.hasNextPage").entity(Boolean.class).isEqualTo(false);
        response.path("sellers.pageInfo.endCursor").valueIsNull();
    }

    // Jokertegnene % og _ fra klienten søges som almindelige tegn og matcher derfor ingen sælgere
    @ParameterizedTest(name = "sellers med search \"{0}\" bruger ikke tegnet som jokertegn")
    @ValueSource(strings = {"%", "_", "R_tro", "!"})
    void sellersTreatsLikeWildcardsAsPlainText(String search) {
        graphQlTester.document(SELLERS_PAGE_QUERY)
                .variable("search", search)
                .execute()
                .path("sellers.totalCount").entity(Integer.class).isEqualTo(0);
    }

    // P2: en sælger hentes med sine anmeldelser, og gennemsnittet er udregnet af databasen
    @Test
    @DisplayName("P2: seller(id) giver sælgeren med anmeldelser, averageRating og reviewCount")
    void sellerReturnsReviewsAndAverageRating() {
        GraphQlTester.Response response = graphQlTester.document("""
                query SellerWithReviews($id: ID!) {
                    seller(id: $id) {
                        id name description averageRating reviewCount
                        reviews { id rating comment authorName createdAt }
                    }
                }""")
                .variable("id", "1")
                .execute();

        response.path("seller.name").entity(String.class).isEqualTo("Retro Møbler");
        response.path("seller.averageRating").entity(Double.class).isEqualTo(4.5);
        response.path("seller.reviewCount").entity(Integer.class).isEqualTo(2);
        response.path("seller.reviews[*].authorName").entityList(String.class).containsExactly("bo", "clara");
        response.path("seller.reviews[*].rating").entityList(Integer.class).containsExactly(5, 4);
        response.path("seller.reviews[0].comment").entity(String.class)
                .isEqualTo("Skænken var præcis som beskrevet, og den blev leveret til tiden.");
    }

    // En sælger uden anmeldelser har averageRating null, reviewCount 0 og en tom liste af anmeldelser
    @Test
    @DisplayName("seller(id) for en sælger uden anmeldelser giver averageRating null og ingen anmeldelser")
    void sellerWithoutReviewsHasNoAverageRating() {
        GraphQlTester.Response response = graphQlTester.document("""
                { seller(id: 4) { name averageRating reviewCount reviews { id } } }""").execute();

        response.path("seller.name").entity(String.class).isEqualTo("Urmager Holm");
        response.path("seller.averageRating").valueIsNull();
        response.path("seller.reviewCount").entity(Integer.class).isEqualTo(0);
        response.path("seller.reviews").entityList(Object.class).hasSize(0);
    }

    // Anmeldelserne for alle sælgere på en side kommer med, også når sælgerne har forskelligt antal anmeldelser
    @Test
    @DisplayName("sellers med reviews giver hver sælger sine egne anmeldelser")
    void sellersReturnsReviewsForEverySeller() {
        GraphQlTester.Response response = graphQlTester.document("""
                { sellers { edges { node { id reviewCount reviews { authorName seller { id } } } } } }""").execute();

        response.path("sellers.edges[*].node.reviewCount").entityList(Integer.class).containsExactly(2, 1, 1, 0);
        response.path("sellers.edges[0].node.reviews[*].authorName").entityList(String.class)
                .containsExactly("bo", "clara");
        response.path("sellers.edges[1].node.reviews[*].authorName").entityList(String.class).containsExactly("anna");
        response.path("sellers.edges[2].node.reviews[*].seller.id").entityList(String.class).containsExactly("3");
        response.path("sellers.edges[3].node.reviews").entityList(Object.class).hasSize(0);
    }

    // Aliaser henter det samme felt to gange med forskellige argumenter, og et fragment genbruger feltlisten
    @Test
    @DisplayName("Aliaser og et fragment henter to sælgere i ét kald")
    void aliasesAndFragmentFetchTwoSellersInOneRequest() {
        GraphQlTester.Response response = graphQlTester.document("""
                query CompareSellers($firstId: ID!, $secondId: ID!) {
                    firstSeller: seller(id: $firstId) { ...sellerSummary }
                    secondSeller: seller(id: $secondId) { ...sellerSummary }
                }

                fragment sellerSummary on Seller {
                    name
                    averageRating
                    reviewCount
                }""")
                .variable("firstId", "1")
                .variable("secondId", "2")
                .execute();

        response.path("firstSeller.name").entity(String.class).isEqualTo("Retro Møbler");
        response.path("firstSeller.averageRating").entity(Double.class).isEqualTo(4.5);
        response.path("secondSeller.name").entity(String.class).isEqualTo("Cykelkælderen");
        response.path("secondSeller.averageRating").entity(Double.class).isEqualTo(3.0);
    }

    // seller er nullable i skemaet: et id, der ikke findes, giver null og ingen fejl
    @Test
    @DisplayName("seller(id) med et id, der ikke findes, giver null uden fejl")
    void sellerWithUnknownIdReturnsNull() {
        graphQlTester.document("{ seller(id: 9999) { name } }")
                .execute()
                .path("seller").valueIsNull();
    }

    // Et id, der ikke er et positivt heltal, afvises, før det når databasen
    @ParameterizedTest(name = "seller(id: \"{0}\") giver VALIDATION_ERROR")
    @ValueSource(strings = {"abc", "0", "-1", "1.5", "1 OR 1=1", "99999999999999999999"})
    void sellerWithInvalidIdReturnsValidationError(String invalidId) {
        GraphQlTester.Response response = graphQlTester.document("query($id: ID!) { seller(id: $id) { name } }")
                .variable("id", invalidId)
                .execute();

        assertErrorCode(response, "VALIDATION_ERROR");
    }

    // N11: SQL i søgeteksten sendes til databasen som en parameter og bliver derfor søgt som almindelig tekst
    @ParameterizedTest(name = "N11: sellers med search \"{0}\" giver ingen resultater og ændrer ingenting")
    @ValueSource(strings = {
            "' OR '1'='1",
            "'; DROP TABLE sellers; --",
            "\" OR \"\"=\"",
            "x' UNION SELECT password_hash FROM users --"})
    void sellersWithSqlInjectionInSearchFindsNothing(String sqlInjection) {
        GraphQlTester.Response response = graphQlTester.document(SELLERS_PAGE_QUERY)
                .variable("search", sqlInjection)
                .execute();

        response.path("sellers.totalCount").entity(Integer.class).isEqualTo(0);
        response.path("sellers.edges").entityList(Object.class).hasSize(0);
        assertThat(countRows("sellers")).isEqualTo(4);
        assertThat(countRows("users")).isEqualTo(4);
    }

    // N13: et felt, der ikke står i skemaet, afvises af valideringen, før noget bliver udført
    @Test
    @DisplayName("N13: et ukendt felt giver en valideringsfejl og ingen data")
    void unknownFieldIsRejectedByValidation() {
        GraphQlTester.Response response = graphQlTester.document("""
                { sellers { edges { node { name passwordHash } } } }""").execute();

        response.errors().satisfy(errors -> {
            assertThat(errors).hasSize(1);
            assertThat(errors.getFirst().getExtensions()).containsEntry("classification", "ValidationError");
            assertThat(errors.getFirst().getMessage()).contains("passwordHash");
        });
    }

    // N16: first skal være mellem 1 og 100, så en klient ikke kan hente hele tabellen i ét kald
    @ParameterizedTest(name = "N16: sellers(first: {0}) giver VALIDATION_ERROR")
    @ValueSource(ints = {101, 100000, 0, -1})
    void sellersWithFirstOutsideLimitsReturnsValidationError(int first) {
        GraphQlTester.Response response = graphQlTester.document(SELLERS_PAGE_QUERY)
                .variable("first", first)
                .execute();

        assertErrorCode(response, "VALIDATION_ERROR");
    }

    // Den største tilladte side er 100
    @Test
    @DisplayName("sellers(first: 100) er tilladt")
    void sellersWithMaximumFirstIsAllowed() {
        graphQlTester.document(SELLERS_PAGE_QUERY)
                .variable("first", 100)
                .execute()
                .path("sellers.edges").entityList(Object.class).hasSize(4);
    }

    // En cursor, som API'et ikke selv har lavet, afvises
    @ParameterizedTest(name = "sellers(after: \"{0}\") giver VALIDATION_ERROR")
    @ValueSource(strings = {"ikke-base64!", "YWJj", "", "MCBPUiAxPTE="})
    void sellersWithInvalidCursorReturnsValidationError(String invalidCursor) {
        GraphQlTester.Response response = graphQlTester.document(SELLERS_PAGE_QUERY)
                .variable("after", invalidCursor)
                .execute();

        assertErrorCode(response, "VALIDATION_ERROR");
    }

    // En søgetekst over 100 tegn afvises
    @Test
    @DisplayName("sellers med en søgetekst på 101 tegn giver VALIDATION_ERROR")
    void sellersWithTooLongSearchReturnsValidationError() {
        GraphQlTester.Response response = graphQlTester.document(SELLERS_PAGE_QUERY)
                .variable("search", "a".repeat(101))
                .execute();

        assertErrorCode(response, "VALIDATION_ERROR");
    }

    // En fejlbesked må aldrig gentage klientens tekst, for så kunne den bruges til at sende HTML tilbage til en browser
    @Test
    @DisplayName("Fejlbeskeder gentager ikke klientens input")
    void errorMessagesDoNotEchoClientInput() {
        String maliciousId = "<script>alert(1)</script>";

        graphQlTester.document("query($id: ID!) { seller(id: $id) { name } }")
                .variable("id", maliciousId)
                .execute()
                .errors().satisfy(errors -> assertThat(errors)
                        .extracting(error -> error.getMessage())
                        .isEqualTo(List.of("id skal være et positivt heltal")));
    }
}
