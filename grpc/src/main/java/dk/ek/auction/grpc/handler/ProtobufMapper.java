package dk.ek.auction.grpc.handler;

import java.time.Instant;

import com.google.protobuf.Timestamp;
import dk.ek.auction.grpc.model.AuctionView;
import dk.ek.auction.grpc.model.BidPlacedEvent;
import dk.ek.auction.grpc.protocol.Auction;
import dk.ek.auction.grpc.protocol.AuctionJoined;
import dk.ek.auction.grpc.protocol.BidError;
import dk.ek.auction.grpc.protocol.BidErrorCode;
import dk.ek.auction.grpc.protocol.BidPlaced;
import dk.ek.auction.grpc.protocol.BidStreamResponse;

import org.springframework.stereotype.Component;

// Oversætter forretningslogikkens data til de beskeder, der er genereret fra bidding.proto
@Component
public class ProtobufMapper {

    // Oversætter en auktion fra databasen til en Auction-besked
    public Auction toAuction(AuctionView auction) {
        Auction.Builder auctionBuilder = Auction.newBuilder()
                .setId(auction.id())
                .setTitle(auction.title())
                .setDescription(auction.description())
                .setSellerName(auction.sellerName())
                .setStartingPrice(auction.startingPrice())
                .setMinimumIncrement(auction.minimumIncrement())
                .setCurrentPrice(auction.currentPrice())
                .setMinimumNextBid(auction.minimumNextBid())
                .setStartsAt(toTimestamp(auction.startsAt()))
                .setEndsAt(toTimestamp(auction.endsAt()))
                .setStatus(auction.status())
                .setBidCount(auction.bidCount());
        // Feltet er optional og udelades, hvis ingen har budt
        if (auction.highestBidderName() != null) {
            auctionBuilder.setHighestBidderName(auction.highestBidderName());
        }
        return auctionBuilder.build();
    }

    // Opretter svaret på join_auction, som bekræfter, at streamen følger auktionen
    public BidStreamResponse toAuctionJoined(String requestId, AuctionView auction) {
        AuctionJoined auctionJoined = AuctionJoined.newBuilder()
                .setRequestId(requestId)
                .setAuction(toAuction(auction))
                .build();
        return BidStreamResponse.newBuilder().setAuctionJoined(auctionJoined).build();
    }

    // Oversætter et accepteret bud til den hændelse, der sendes til alle, der følger auktionen
    public BidStreamResponse toBidPlaced(BidPlacedEvent bidPlacedEvent) {
        BidPlaced bidPlaced = BidPlaced.newBuilder()
                .setAuctionId(bidPlacedEvent.auctionId())
                .setBidId(bidPlacedEvent.bidId())
                .setBidderId(bidPlacedEvent.bidderId())
                .setBidderName(bidPlacedEvent.bidderName())
                .setAmount(bidPlacedEvent.amount())
                .setPlacedAt(toTimestamp(bidPlacedEvent.placedAt()))
                .build();
        return BidStreamResponse.newBuilder().setBidPlaced(bidPlaced).build();
    }

    // Opretter en fejlbesked til afsenderen. request_id er tomt, hvis det ikke kunne læses
    public BidStreamResponse toBidError(String requestId, BidErrorCode errorCode, String message) {
        BidError bidError = BidError.newBuilder()
                .setRequestId(requestId == null ? "" : requestId)
                .setCode(errorCode)
                .setMessage(message)
                .build();
        return BidStreamResponse.newBuilder().setBidError(bidError).build();
    }

    // Oversætter et tidspunkt til Protobufs Timestamp
    private Timestamp toTimestamp(Instant instant) {
        return Timestamp.newBuilder()
                .setSeconds(instant.getEpochSecond())
                .setNanos(instant.getNano())
                .build();
    }
}
