package dk.ek.auction.graphql.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dk.ek.auction.graphql.model.Connection;
import dk.ek.auction.graphql.model.Seller;
import dk.ek.auction.graphql.model.SellerReview;
import dk.ek.auction.graphql.service.SellerReviewService;
import dk.ek.auction.graphql.service.SellerService;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.BatchMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

// Resolvers for sælgere: Query.sellers, Query.seller og Seller.reviews
@Controller
public class SellerController {

    private final SellerService sellerService;
    private final SellerReviewService sellerReviewService;

    // Modtager de to services fra Spring
    public SellerController(SellerService sellerService, SellerReviewService sellerReviewService) {
        this.sellerService = sellerService;
        this.sellerReviewService = sellerReviewService;
    }

    // Query.sellers: én side af sælgere med søgning og cursor-pagination. Kræver ikke login
    @QueryMapping
    public Connection<Seller> sellers(@Argument String search, @Argument Integer first, @Argument String after) {
        return sellerService.findSellers(search, first, after);
    }

    // Query.seller: én sælger ud fra id, eller null hvis sælgeren ikke findes. Kræver ikke login
    @QueryMapping
    public Seller seller(@Argument String id) {
        return sellerService.findSeller(id).orElse(null);
    }

    // Seller.reviews: henter anmeldelserne for alle sælgere i svaret i én SQL-forespørgsel i stedet for én per sælger
    @BatchMapping
    public Map<Seller, List<SellerReview>> reviews(List<Seller> sellers) {
        List<Long> sellerIds = sellers.stream().map(Seller::id).toList();
        Map<Long, List<SellerReview>> reviewsBySellerId = sellerReviewService.findReviewsBySellerId(sellerIds);
        Map<Seller, List<SellerReview>> reviewsBySeller = new LinkedHashMap<>();
        for (Seller seller : sellers) {
            reviewsBySeller.put(seller, reviewsBySellerId.getOrDefault(seller.id(), List.of()));
        }
        return reviewsBySeller;
    }
}
