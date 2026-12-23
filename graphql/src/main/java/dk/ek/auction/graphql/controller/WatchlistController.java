package dk.ek.auction.graphql.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dk.ek.auction.graphql.model.Auction;
import dk.ek.auction.graphql.model.User;
import dk.ek.auction.graphql.model.WatchlistEntry;
import dk.ek.auction.graphql.security.AuthenticatedUser;
import dk.ek.auction.graphql.security.AuthenticationContext;
import dk.ek.auction.graphql.service.AuctionService;
import dk.ek.auction.graphql.service.WatchlistService;

import graphql.GraphQLContext;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.BatchMapping;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

// Resolvers for watchlisten: User.watchlist, WatchlistEntry.auction, Mutation.addToWatchlist og Mutation.removeFromWatchlist
@Controller
public class WatchlistController {

    private final WatchlistService watchlistService;
    private final AuctionService auctionService;

    // Modtager de to services fra Spring
    public WatchlistController(WatchlistService watchlistService, AuctionService auctionService) {
        this.watchlistService = watchlistService;
        this.auctionService = auctionService;
    }

    // User.watchlist: brugerens watchlist. User kan kun hentes gennem me, så det er altid den indloggede brugers egen
    @SchemaMapping
    public List<WatchlistEntry> watchlist(User user) {
        return watchlistService.findWatchlist(user.id());
    }

    // WatchlistEntry.auction: henter auktionerne for hele watchlisten i én SQL-forespørgsel i stedet for én per række
    @BatchMapping
    public Map<WatchlistEntry, Auction> auction(List<WatchlistEntry> watchlistEntries) {
        List<Long> auctionIds = watchlistEntries.stream().map(WatchlistEntry::auctionId).distinct().toList();
        Map<Long, Auction> auctionsById = auctionService.findAuctionsById(auctionIds);
        Map<WatchlistEntry, Auction> auctionsByWatchlistEntry = new LinkedHashMap<>();
        for (WatchlistEntry watchlistEntry : watchlistEntries) {
            auctionsByWatchlistEntry.put(watchlistEntry, auctionsById.get(watchlistEntry.auctionId()));
        }
        return auctionsByWatchlistEntry;
    }

    // Mutation.addToWatchlist: sætter en auktion på den indloggede brugers watchlist. Kræver login
    @MutationMapping
    public WatchlistEntry addToWatchlist(@Argument String auctionId, GraphQLContext graphQlContext) {
        AuthenticatedUser authenticatedUser = AuthenticationContext.requireAuthenticatedUser(graphQlContext);
        return watchlistService.addToWatchlist(authenticatedUser.id(), auctionId);
    }

    // Mutation.removeFromWatchlist: fjerner en auktion fra den indloggede brugers watchlist. Kræver login
    @MutationMapping
    public boolean removeFromWatchlist(@Argument String auctionId, GraphQLContext graphQlContext) {
        AuthenticatedUser authenticatedUser = AuthenticationContext.requireAuthenticatedUser(graphQlContext);
        return watchlistService.removeFromWatchlist(authenticatedUser.id(), auctionId);
    }
}
