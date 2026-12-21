package dk.ek.auction.graphql.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dk.ek.auction.graphql.model.Auction;
import dk.ek.auction.graphql.model.Connection;
import dk.ek.auction.graphql.model.Seller;
import dk.ek.auction.graphql.service.AuctionService;
import dk.ek.auction.graphql.service.SellerService;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.BatchMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

// Resolvers for auktioner: Query.auctions og Auction.seller
@Controller
public class AuctionController {

    private final AuctionService auctionService;
    private final SellerService sellerService;

    // Modtager de to services fra Spring
    public AuctionController(AuctionService auctionService, SellerService sellerService) {
        this.auctionService = auctionService;
        this.sellerService = sellerService;
    }

    // Query.auctions: én side af auktioner med søgning og cursor-pagination. Kræver ikke login
    @QueryMapping
    public Connection<Auction> auctions(@Argument String search, @Argument Integer first, @Argument String after) {
        return auctionService.findAuctions(search, first, after);
    }

    // Auction.seller: henter sælgerne for alle auktioner i svaret i én SQL-forespørgsel i stedet for én per auktion
    @BatchMapping
    public Map<Auction, Seller> seller(List<Auction> auctions) {
        List<Long> sellerIds = auctions.stream().map(Auction::sellerId).distinct().toList();
        Map<Long, Seller> sellersById = sellerService.findSellersById(sellerIds);
        Map<Auction, Seller> sellersByAuction = new LinkedHashMap<>();
        for (Auction auction : auctions) {
            sellersByAuction.put(auction, sellersById.get(auction.sellerId()));
        }
        return sellersByAuction;
    }
}
