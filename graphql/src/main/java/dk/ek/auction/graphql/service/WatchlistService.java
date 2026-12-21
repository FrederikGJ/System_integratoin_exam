package dk.ek.auction.graphql.service;

import java.util.List;

import dk.ek.auction.graphql.error.ApiException;
import dk.ek.auction.graphql.error.ErrorCode;
import dk.ek.auction.graphql.model.WatchlistEntry;
import dk.ek.auction.graphql.repository.AuctionRepository;
import dk.ek.auction.graphql.repository.WatchlistRepository;
import dk.ek.auction.graphql.validation.InputValidator;

import org.springframework.stereotype.Service;

@Service
public class WatchlistService {

    private final WatchlistRepository watchlistRepository;
    private final AuctionRepository auctionRepository;

    // Modtager de to repositories fra Spring
    public WatchlistService(WatchlistRepository watchlistRepository, AuctionRepository auctionRepository) {
        this.watchlistRepository = watchlistRepository;
        this.auctionRepository = auctionRepository;
    }

    // Henter en brugers watchlist
    public List<WatchlistEntry> findWatchlist(long userId) {
        return watchlistRepository.findByUserId(userId);
    }

    // Sætter en auktion på en brugers watchlist. Fejler, hvis auktionen ikke findes eller allerede står der
    public WatchlistEntry addToWatchlist(long userId, String auctionId) {
        long parsedAuctionId = InputValidator.parseId("auctionId", auctionId);
        if (!auctionRepository.existsById(parsedAuctionId)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Auktionen findes ikke");
        }
        return watchlistRepository.insertIfAbsent(userId, parsedAuctionId)
                .orElseThrow(() -> new ApiException(ErrorCode.ALREADY_EXISTS, "Auktionen står allerede på din watchlist"));
    }

    // Fjerner en auktion fra en brugers watchlist og fortæller, om auktionen stod der
    public boolean removeFromWatchlist(long userId, String auctionId) {
        long parsedAuctionId = InputValidator.parseId("auctionId", auctionId);
        return watchlistRepository.delete(userId, parsedAuctionId);
    }
}
