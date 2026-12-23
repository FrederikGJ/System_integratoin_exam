package dk.ek.auction.graphql.service;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import dk.ek.auction.graphql.error.ApiException;
import dk.ek.auction.graphql.error.ErrorCode;
import dk.ek.auction.graphql.model.CreateSellerReviewInput;
import dk.ek.auction.graphql.model.SellerReview;
import dk.ek.auction.graphql.repository.SellerRepository;
import dk.ek.auction.graphql.repository.SellerReviewRepository;
import dk.ek.auction.graphql.validation.InputValidator;

import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

@Service
public class SellerReviewService {

    private static final int MINIMUM_RATING = 1;
    private static final int MAXIMUM_RATING = 5;
    private static final int MAXIMUM_COMMENT_LENGTH = 1000;

    private final SellerReviewRepository sellerReviewRepository;
    private final SellerRepository sellerRepository;

    // Modtager de to repositories fra Spring
    public SellerReviewService(SellerReviewRepository sellerReviewRepository, SellerRepository sellerRepository) {
        this.sellerReviewRepository = sellerReviewRepository;
        this.sellerRepository = sellerRepository;
    }

    // Opretter en brugers anmeldelse af en sælger, hvis inputtet er gyldigt, og brugeren ikke har anmeldt sælgeren før
    public SellerReview createSellerReview(long authorId, CreateSellerReviewInput input) {
        long sellerId = InputValidator.parseId("sellerId", input.sellerId());
        if (input.rating() < MINIMUM_RATING || input.rating() > MAXIMUM_RATING) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR,
                    "rating skal være mellem " + MINIMUM_RATING + " og " + MAXIMUM_RATING);
        }
        String comment = InputValidator.requireText("comment", input.comment(), MAXIMUM_COMMENT_LENGTH);
        if (!sellerRepository.existsById(sellerId)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Sælgeren findes ikke");
        }
        return sellerReviewRepository.insertIfAbsent(sellerId, authorId, input.rating(), escapeHtml(comment))
                .orElseThrow(() -> new ApiException(ErrorCode.ALREADY_EXISTS, "Du har allerede anmeldt denne sælger"));
    }

    // Henter anmeldelserne af flere sælgere på én gang og returnerer dem grupperet efter sælgerens id
    public Map<Long, List<SellerReview>> findReviewsBySellerId(Collection<Long> sellerIds) {
        return sellerReviewRepository.findBySellerIds(sellerIds).stream()
                .collect(Collectors.groupingBy(SellerReview::sellerId));
    }

    // Erstatter <, >, &, " og ' med HTML-koder, så en kommentar med <script> bliver til tekst og ikke til kode (XSS)
    private String escapeHtml(String text) {
        return HtmlUtils.htmlEscape(text, StandardCharsets.UTF_8.name());
    }
}
