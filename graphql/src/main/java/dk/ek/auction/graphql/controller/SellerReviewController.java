package dk.ek.auction.graphql.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dk.ek.auction.graphql.model.CreateSellerReviewInput;
import dk.ek.auction.graphql.model.Seller;
import dk.ek.auction.graphql.model.SellerReview;
import dk.ek.auction.graphql.security.AuthenticatedUser;
import dk.ek.auction.graphql.security.AuthenticationContext;
import dk.ek.auction.graphql.service.SellerReviewService;
import dk.ek.auction.graphql.service.SellerService;

import graphql.GraphQLContext;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.BatchMapping;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

// Resolvers for anmeldelser: Mutation.createSellerReview og SellerReview.seller
@Controller
public class SellerReviewController {

    private final SellerReviewService sellerReviewService;
    private final SellerService sellerService;

    // Modtager de to services fra Spring
    public SellerReviewController(SellerReviewService sellerReviewService, SellerService sellerService) {
        this.sellerReviewService = sellerReviewService;
        this.sellerService = sellerService;
    }

    // Mutation.createSellerReview: opretter den indloggede brugers anmeldelse af en sælger. Kræver login
    @MutationMapping
    public SellerReview createSellerReview(@Argument CreateSellerReviewInput input, GraphQLContext graphQlContext) {
        AuthenticatedUser authenticatedUser = AuthenticationContext.requireAuthenticatedUser(graphQlContext);
        return sellerReviewService.createSellerReview(authenticatedUser.id(), input);
    }

    // SellerReview.seller: henter de anmeldte sælgere i én SQL-forespørgsel, så averageRating har en ny anmeldelse med
    @BatchMapping
    public Map<SellerReview, Seller> seller(List<SellerReview> sellerReviews) {
        List<Long> sellerIds = sellerReviews.stream().map(SellerReview::sellerId).distinct().toList();
        Map<Long, Seller> sellersById = sellerService.findSellersById(sellerIds);
        Map<SellerReview, Seller> sellersByReview = new LinkedHashMap<>();
        for (SellerReview sellerReview : sellerReviews) {
            sellersByReview.put(sellerReview, sellersById.get(sellerReview.sellerId()));
        }
        return sellersByReview;
    }
}
