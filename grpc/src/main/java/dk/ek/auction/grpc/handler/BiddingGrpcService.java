package dk.ek.auction.grpc.handler;

import java.util.stream.Stream;

import dk.ek.auction.grpc.model.AuctionView;
import dk.ek.auction.grpc.model.BidPlacedEvent;
import dk.ek.auction.grpc.model.BiddingException;
import dk.ek.auction.grpc.protocol.BidErrorCode;
import dk.ek.auction.grpc.protocol.BidStreamRequest;
import dk.ek.auction.grpc.protocol.BidStreamResponse;
import dk.ek.auction.grpc.protocol.BiddingServiceGrpc;
import dk.ek.auction.grpc.protocol.GetAuctionRequest;
import dk.ek.auction.grpc.protocol.GetAuctionResponse;
import dk.ek.auction.grpc.protocol.JoinAuction;
import dk.ek.auction.grpc.protocol.PlaceBid;
import dk.ek.auction.grpc.service.BiddingService;
import dk.ek.auction.grpc.session.AuctionStreamRegistry;
import dk.ek.auction.grpc.session.BidStreamConnection;
import dk.ek.auction.grpc.session.Participation;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.grpc.server.service.GrpcService;

// Modtager gRPC-kaldene GetAuction og BidStream fra bidding.proto og fordeler dem på forretningslogikken
@GrpcService
public class BiddingGrpcService extends BiddingServiceGrpc.BiddingServiceImplBase {

    private static final Logger logger = LoggerFactory.getLogger(BiddingGrpcService.class);
    private static final int AUCTION_LOCK_COUNT = 64;
    private static final String INTERNAL_ERROR_MESSAGE = "Der opstod en intern fejl";

    private final RequestValidator requestValidator;
    private final BiddingService biddingService;
    private final AuctionStreamRegistry auctionStreamRegistry;
    private final ProtobufMapper protobufMapper;

    // Låse, der sørger for, at hændelser på samme auktion sendes ud i den rækkefølge, de skete.
    // Antallet er fast, så klienter ikke kan få serveren til at oprette ubegrænset mange låse.
    private final Object[] auctionLocks = Stream.generate(Object::new).limit(AUCTION_LOCK_COUNT).toArray();

    // Modtager validator, forretningslogik, stream-register og mapper fra Spring
    public BiddingGrpcService(RequestValidator requestValidator, BiddingService biddingService,
            AuctionStreamRegistry auctionStreamRegistry, ProtobufMapper protobufMapper) {
        this.requestValidator = requestValidator;
        this.biddingService = biddingService;
        this.auctionStreamRegistry = auctionStreamRegistry;
        this.protobufMapper = protobufMapper;
    }

    // Unary: henter én auktion og sender præcis ét svar eller en fejlstatus
    @Override
    public void getAuction(GetAuctionRequest request, StreamObserver<GetAuctionResponse> responseObserver) {
        try {
            long auctionId = requestValidator.readIdentifier(request.getAuctionId(), "auction_id");
            AuctionView auction = biddingService.getAuction(auctionId);
            responseObserver.onNext(GetAuctionResponse.newBuilder()
                    .setAuction(protobufMapper.toAuction(auction))
                    .build());
            responseObserver.onCompleted();
        } catch (BiddingException exception) {
            responseObserver.onError(toStatus(exception).asRuntimeException());
        } catch (RuntimeException exception) {
            // Detaljerne (fx SQL-fejl og stack trace) logges kun på serveren og sendes aldrig til klienten.
            logger.error("Uventet fejl under GetAuction", exception);
            responseObserver.onError(Status.INTERNAL.withDescription(INTERNAL_ERROR_MESSAGE).asRuntimeException());
        }
    }

    // Bidirectional streaming: åbner en bud-stream, hvor klienten sender bud og modtager alle nye bud på auktionen
    @Override
    public StreamObserver<BidStreamRequest> bidStream(StreamObserver<BidStreamResponse> responseObserver) {
        BidStreamConnection connection = new BidStreamConnection(responseObserver);
        return new BidStreamRequestObserver(connection, this, auctionStreamRegistry);
    }

    // Behandler én besked på bud-streamen og svarer med et resultat eller en BidError. Streamen forbliver åben
    void handleBidStreamRequest(BidStreamConnection connection, BidStreamRequest request) {
        String requestId = null;
        try {
            requestId = requestValidator.readRequestId(request.getRequestId());
            switch (request.getActionCase()) {
                case JOIN_AUCTION -> handleJoinAuction(connection, requestId, request.getJoinAuction());
                case PLACE_BID -> handlePlaceBid(connection, request.getPlaceBid());
                case ACTION_NOT_SET -> throw new BiddingException(BidErrorCode.INVALID_MESSAGE,
                        "Beskeden skal indeholde join_auction eller place_bid");
            }
        } catch (BiddingException exception) {
            connection.send(protobufMapper.toBidError(requestId, exception.errorCode(), exception.getMessage()));
        } catch (RuntimeException exception) {
            logger.error("Uventet fejl under behandling af en besked på bud-streamen", exception);
            connection.send(protobufMapper.toBidError(requestId, BidErrorCode.INTERNAL_ERROR, INTERNAL_ERROR_MESSAGE));
        }
    }

    // Tilmelder streamen til auktionen, så den modtager alle nye bud, og bekræfter det over for klienten
    private void handleJoinAuction(BidStreamConnection connection, String requestId, JoinAuction joinAuction) {
        long auctionId = requestValidator.readIdentifier(joinAuction.getAuctionId(), "auction_id");
        long bidderId = requestValidator.readIdentifier(joinAuction.getBidderId(), "bidder_id");
        synchronized (lockForAuction(auctionId)) {
            AuctionView auction = biddingService.joinAuction(auctionId, bidderId);
            auctionStreamRegistry.join(connection, auctionId, bidderId);
            connection.send(protobufMapper.toAuctionJoined(requestId, auction));
        }
    }

    // Afgiver et bud på den joinede auktion og sender det ud til alle, der følger auktionen
    private void handlePlaceBid(BidStreamConnection connection, PlaceBid placeBid) {
        long amount = requestValidator.readAmount(placeBid.getAmount());
        Participation participation = auctionStreamRegistry.findParticipation(connection)
                .orElseThrow(() -> new BiddingException(BidErrorCode.NOT_JOINED, "Send join_auction, før der kan bydes"));
        synchronized (lockForAuction(participation.auctionId())) {
            BidPlacedEvent bidPlacedEvent = biddingService.placeBid(
                    participation.auctionId(), participation.bidderId(), amount);
            broadcastToAuction(participation.auctionId(), protobufMapper.toBidPlaced(bidPlacedEvent));
        }
    }

    // Sender en besked til alle streams, der følger auktionen, også den der afgav buddet
    private void broadcastToAuction(long auctionId, BidStreamResponse response) {
        for (BidStreamConnection recipient : auctionStreamRegistry.findConnectionsFollowing(auctionId)) {
            recipient.send(response);
        }
    }

    // Finder låsen for en auktion
    private Object lockForAuction(long auctionId) {
        return auctionLocks[Math.floorMod(Long.hashCode(auctionId), AUCTION_LOCK_COUNT)];
    }

    // Oversætter en fejl fra forretningslogikken til den tilsvarende gRPC-statuskode
    private Status toStatus(BiddingException exception) {
        Status status = switch (exception.errorCode()) {
            case INVALID_MESSAGE -> Status.INVALID_ARGUMENT;
            case AUCTION_NOT_FOUND, BIDDER_NOT_FOUND -> Status.NOT_FOUND;
            case NOT_JOINED, AUCTION_NOT_OPEN, BID_TOO_LOW -> Status.FAILED_PRECONDITION;
            default -> Status.INTERNAL;
        };
        return status.withDescription(exception.getMessage());
    }
}
