package dk.ek.auction.grpc.service;

import dk.ek.auction.grpc.model.AuctionView;
import dk.ek.auction.grpc.model.BidPlacedEvent;
import dk.ek.auction.grpc.model.BiddingException;
import dk.ek.auction.grpc.protocol.AuctionStatus;
import dk.ek.auction.grpc.protocol.BidErrorCode;
import dk.ek.auction.grpc.repository.AuctionRepository;
import dk.ek.auction.grpc.repository.BidRepository;
import dk.ek.auction.grpc.repository.Bidder;
import dk.ek.auction.grpc.repository.BidderRepository;
import dk.ek.auction.grpc.repository.PlacedBid;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BiddingService {

    private final AuctionRepository auctionRepository;
    private final BidderRepository bidderRepository;
    private final BidRepository bidRepository;

    // Modtager de tre repositories fra Spring
    public BiddingService(AuctionRepository auctionRepository, BidderRepository bidderRepository, BidRepository bidRepository) {
        this.auctionRepository = auctionRepository;
        this.bidderRepository = bidderRepository;
        this.bidRepository = bidRepository;
    }

    // Henter en auktion og fejler, hvis den ikke findes
    public AuctionView getAuction(long auctionId) {
        return auctionRepository.findById(auctionId)
                .orElseThrow(() -> new BiddingException(BidErrorCode.AUCTION_NOT_FOUND, "Auktionen findes ikke"));
    }

    // Kontrollerer, at både auktion og budgiver findes, før en budgiver må følge auktionen
    public AuctionView joinAuction(long auctionId, long bidderId) {
        AuctionView auction = getAuction(auctionId);
        findBidder(bidderId);
        return auction;
    }

    // Gemmer et bud, hvis auktionen er åben og buddet er højt nok. Prisændring og budhistorik sker i én transaktion
    @Transactional
    public BidPlacedEvent placeBid(long auctionId, long bidderId, long amount) {
        Bidder bidder = findBidder(bidderId);
        boolean bidWasAccepted = auctionRepository.raisePriceIfBidIsValid(auctionId, bidderId, amount);
        if (!bidWasAccepted) {
            throw explainRejectedBid(auctionId);
        }
        PlacedBid placedBid = bidRepository.insert(auctionId, bidderId, amount);
        return new BidPlacedEvent(auctionId, placedBid.id(), bidderId, bidder.username(), amount, placedBid.placedAt());
    }

    // Henter en budgiver og fejler, hvis den ikke findes
    private Bidder findBidder(long bidderId) {
        return bidderRepository.findById(bidderId)
                .orElseThrow(() -> new BiddingException(BidErrorCode.BIDDER_NOT_FOUND, "Budgiveren findes ikke"));
    }

    // Finder årsagen til, at et bud blev afvist: auktionen findes ikke, er ikke åben, eller buddet er for lavt
    private BiddingException explainRejectedBid(long auctionId) {
        AuctionView auction = getAuction(auctionId);
        if (auction.status() == AuctionStatus.UPCOMING) {
            return new BiddingException(BidErrorCode.AUCTION_NOT_OPEN, "Auktionen er ikke startet endnu");
        }
        if (auction.status() == AuctionStatus.CLOSED) {
            return new BiddingException(BidErrorCode.AUCTION_NOT_OPEN, "Auktionen er lukket");
        }
        return new BiddingException(BidErrorCode.BID_TOO_LOW, "Buddet skal være mindst " + auction.minimumNextBid());
    }
}
