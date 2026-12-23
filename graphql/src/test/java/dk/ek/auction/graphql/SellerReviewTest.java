package dk.ek.auction.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.graphql.test.tester.HttpGraphQlTester;

// Mutationen createSellerReview: nyt gennemsnit i samme kald, validering, dubletter og XSS
class SellerReviewTest extends IntegrationTestBase {

    private static final String CREATE_SELLER_REVIEW_MUTATION = """
            mutation CreateSellerReview($input: CreateSellerReviewInput!) {
                createSellerReview(input: $input) {
                    id rating comment authorName createdAt
                    seller { id averageRating reviewCount }
                }
            }""";

    // Inputtet til createSellerReview, som det sendes i variablen $input
    private record ReviewInput(String sellerId, int rating, String comment) {
    }

    // P6: anmeldelsen gemmes, og sælgerens nye gennemsnit kan læses i samme kald (write-then-read)
    @Test
    @DisplayName("P6: createSellerReview gemmer anmeldelsen og giver sælgerens nye averageRating i samme kald")
    void createSellerReviewReturnsReviewAndNewAverageRating() {
        GraphQlTester.Response response = graphQlTesterForAnna().document(CREATE_SELLER_REVIEW_MUTATION)
                .variable("input", new ReviewInput("1", 3, "Pæn skænk, men den havde flere ridser end på billederne."))
                .execute();

        response.path("createSellerReview.id").entity(String.class).isEqualTo("5");
        response.path("createSellerReview.rating").entity(Integer.class).isEqualTo(3);
        response.path("createSellerReview.authorName").entity(String.class).isEqualTo("anna");
        response.path("createSellerReview.comment").entity(String.class)
                .isEqualTo("Pæn skænk, men den havde flere ridser end på billederne.");
        response.path("createSellerReview.seller.averageRating").entity(Double.class).isEqualTo(4.0);
        response.path("createSellerReview.seller.reviewCount").entity(Integer.class).isEqualTo(3);
    }

    // Den nye anmeldelse kan læses af alle gennem den åbne query seller
    @Test
    @DisplayName("En ny anmeldelse kan læses gennem seller(id) uden login")
    void createdReviewIsVisibleThroughSellerQuery() {
        graphQlTesterForBo().document(CREATE_SELLER_REVIEW_MUTATION)
                .variable("input", new ReviewInput("4", 4, "Uret går præcist."))
                .executeAndVerify();

        GraphQlTester.Response response = graphQlTester.document("""
                { seller(id: 4) { averageRating reviewCount reviews { authorName rating comment } } }""").execute();

        response.path("seller.averageRating").entity(Double.class).isEqualTo(4.0);
        response.path("seller.reviewCount").entity(Integer.class).isEqualTo(1);
        response.path("seller.reviews[0].authorName").entity(String.class).isEqualTo("bo");
        response.path("seller.reviews[0].comment").entity(String.class).isEqualTo("Uret går præcist.");
    }

    // N7: rating skal være mellem 1 og 5
    @ParameterizedTest(name = "N7: createSellerReview med rating {0} giver VALIDATION_ERROR")
    @ValueSource(ints = {0, 6, -1, 100})
    void createSellerReviewWithRatingOutsideRangeReturnsValidationError(int invalidRating) {
        GraphQlTester.Response response = graphQlTesterForAnna().document(CREATE_SELLER_REVIEW_MUTATION)
                .variable("input", new ReviewInput("1", invalidRating, "Fin handel"))
                .execute();

        assertErrorCode(response, "VALIDATION_ERROR");
        assertThat(countRows("seller_reviews")).isEqualTo(4);
    }

    // Kommentaren skal have mellem 1 og 1000 tegn, når mellemrum i enderne er fjernet
    @ParameterizedTest(name = "createSellerReview med en kommentar på {0} tegn giver VALIDATION_ERROR")
    @ValueSource(ints = {0, 1001})
    void createSellerReviewWithInvalidCommentLengthReturnsValidationError(int commentLength) {
        GraphQlTester.Response response = graphQlTesterForAnna().document(CREATE_SELLER_REVIEW_MUTATION)
                .variable("input", new ReviewInput("1", 4, "a".repeat(commentLength)))
                .execute();

        assertErrorCode(response, "VALIDATION_ERROR");
        assertThat(countRows("seller_reviews")).isEqualTo(4);
    }

    // En kommentar, der kun består af mellemrum, eller som indeholder et nul-tegn, afvises
    @ParameterizedTest(name = "createSellerReview med en ugyldig kommentar giver VALIDATION_ERROR")
    @ValueSource(strings = {"   ", "\n\t", "Fin\u0000handel"})
    void createSellerReviewWithBlankOrControlCharacterCommentReturnsValidationError(String invalidComment) {
        GraphQlTester.Response response = graphQlTesterForAnna().document(CREATE_SELLER_REVIEW_MUTATION)
                .variable("input", new ReviewInput("1", 4, invalidComment))
                .execute();

        assertErrorCode(response, "VALIDATION_ERROR");
        assertThat(countRows("seller_reviews")).isEqualTo(4);
    }

    // En kommentar på præcis 1000 tegn er tilladt
    @Test
    @DisplayName("createSellerReview med en kommentar på 1000 tegn er tilladt")
    void createSellerReviewWithMaximumCommentLengthIsAllowed() {
        graphQlTesterForAnna().document(CREATE_SELLER_REVIEW_MUTATION)
                .variable("input", new ReviewInput("1", 4, "a".repeat(1000)))
                .execute()
                .path("createSellerReview.comment").entity(String.class).matches(comment -> comment.length() == 1000);
    }

    // N8: en sælger, der ikke findes, kan ikke anmeldes
    @Test
    @DisplayName("N8: createSellerReview med en sælger, der ikke findes, giver NOT_FOUND")
    void createSellerReviewWithUnknownSellerReturnsNotFound() {
        GraphQlTester.Response response = graphQlTesterForAnna().document(CREATE_SELLER_REVIEW_MUTATION)
                .variable("input", new ReviewInput("9999", 4, "Fin handel"))
                .execute();

        assertErrorCode(response, "NOT_FOUND");
        assertThat(countRows("seller_reviews")).isEqualTo(4);
    }

    // Et sellerId, der ikke er et positivt heltal, afvises. Det gælder også forsøg på SQL injection
    @ParameterizedTest(name = "createSellerReview med sellerId \"{0}\" giver VALIDATION_ERROR")
    @ValueSource(strings = {"abc", "1; DROP TABLE seller_reviews", "1 OR 1=1"})
    void createSellerReviewWithInvalidSellerIdReturnsValidationError(String invalidSellerId) {
        GraphQlTester.Response response = graphQlTesterForAnna().document(CREATE_SELLER_REVIEW_MUTATION)
                .variable("input", new ReviewInput(invalidSellerId, 4, "Fin handel"))
                .execute();

        assertErrorCode(response, "VALIDATION_ERROR");
        assertThat(countRows("seller_reviews")).isEqualTo(4);
    }

    // N10: en bruger kan kun anmelde den samme sælger én gang. anna har allerede anmeldt sælger 2 i seed-data
    @Test
    @DisplayName("N10: en anden anmeldelse af samme sælger giver ALREADY_EXISTS")
    void secondReviewOfSameSellerReturnsAlreadyExists() {
        HttpGraphQlTester annaTester = graphQlTesterForAnna();

        GraphQlTester.Response response = annaTester.document(CREATE_SELLER_REVIEW_MUTATION)
                .variable("input", new ReviewInput("2", 5, "Jeg har ændret mening."))
                .execute();

        assertErrorCode(response, "ALREADY_EXISTS");
        assertThat(countRows("seller_reviews")).isEqualTo(4);
        graphQlTester.document("{ seller(id: 2) { averageRating reviewCount } }")
                .execute()
                .path("seller.averageRating").entity(Double.class).isEqualTo(3.0)
                .path("seller.reviewCount").entity(Integer.class).isEqualTo(1);
    }

    // To forskellige brugere kan godt anmelde den samme sælger
    @Test
    @DisplayName("En anden bruger kan anmelde en sælger, som anna allerede har anmeldt")
    void differentUsersCanReviewTheSameSeller() {
        graphQlTesterForBo().document(CREATE_SELLER_REVIEW_MUTATION)
                .variable("input", new ReviewInput("2", 5, "Hurtig levering."))
                .execute()
                .path("createSellerReview.seller.averageRating").entity(Double.class).isEqualTo(4.0)
                .path("createSellerReview.seller.reviewCount").entity(Integer.class).isEqualTo(2);
    }

    // N12: HTML i kommentaren escapes, før den gemmes, så den bliver vist som tekst og aldrig kørt som kode
    @Test
    @DisplayName("N12: <script> i comment gemmes og returneres HTML-escapet")
    void scriptInCommentIsStoredHtmlEscaped() {
        String maliciousComment = "<script>alert('xss')</script><img src=x onerror=\"alert(1)\"> & mere";
        String escapedComment = "&lt;script&gt;alert(&#39;xss&#39;)&lt;/script&gt;"
                + "&lt;img src=x onerror=&quot;alert(1)&quot;&gt; &amp; mere";

        graphQlTesterForAnna().document(CREATE_SELLER_REVIEW_MUTATION)
                .variable("input", new ReviewInput("4", 1, maliciousComment))
                .execute()
                .path("createSellerReview.comment").entity(String.class).isEqualTo(escapedComment);

        String storedComment = jdbcClient.sql("SELECT comment FROM seller_reviews WHERE id = 5")
                .query(String.class).single();
        assertThat(storedComment).isEqualTo(escapedComment).doesNotContain("<", ">", "\"", "'");
        graphQlTester.document("{ seller(id: 4) { reviews { comment } } }")
                .execute()
                .path("seller.reviews[0].comment").entity(String.class).isEqualTo(escapedComment);
    }

    // Danske bogstaver og linjeskift er almindelig tekst og bliver ikke ændret af escapingen
    @Test
    @DisplayName("Danske bogstaver og linjeskift i comment bevares")
    void danishLettersAndLineBreaksAreKept() {
        String comment = "Rødgrød med fløde på Ærø.\nÅh, sikke en skænk!";

        graphQlTesterForAnna().document(CREATE_SELLER_REVIEW_MUTATION)
                .variable("input", new ReviewInput("1", 5, "  " + comment + "  "))
                .execute()
                .path("createSellerReview.comment").entity(String.class).isEqualTo(comment);
    }

    // SQL i kommentaren gemmes som almindelig tekst, fordi den sendes til databasen som en parameter
    @Test
    @DisplayName("SQL injection i comment gemmes som tekst og ændrer ingenting")
    void sqlInjectionInCommentIsStoredAsText() {
        graphQlTesterForAnna().document(CREATE_SELLER_REVIEW_MUTATION)
                .variable("input", new ReviewInput("4", 2, "x'); DROP TABLE seller_reviews; --"))
                .execute()
                .path("createSellerReview.comment").entity(String.class)
                .isEqualTo("x&#39;); DROP TABLE seller_reviews; --");

        assertThat(countRows("seller_reviews")).isEqualTo(5);
    }
}
