package dk.ek.auction.grpc.handler;

import dk.ek.auction.grpc.protocol.BidStreamRequest;
import dk.ek.auction.grpc.session.AuctionStreamRegistry;
import dk.ek.auction.grpc.session.BidStreamConnection;
import io.grpc.stub.StreamObserver;

// Modtager klientens beskeder på én bud-stream. gRPC opretter én af dem, hver gang en klient åbner BidStream
class BidStreamRequestObserver implements StreamObserver<BidStreamRequest> {

    private final BidStreamConnection connection;
    private final BiddingGrpcService biddingGrpcService;
    private final AuctionStreamRegistry auctionStreamRegistry;

    // Kobler streamen sammen med servicen, der behandler beskederne
    BidStreamRequestObserver(BidStreamConnection connection, BiddingGrpcService biddingGrpcService,
            AuctionStreamRegistry auctionStreamRegistry) {
        this.connection = connection;
        this.biddingGrpcService = biddingGrpcService;
        this.auctionStreamRegistry = auctionStreamRegistry;
    }

    // Behandler én besked fra klienten
    @Override
    public void onNext(BidStreamRequest request) {
        biddingGrpcService.handleBidStreamRequest(connection, request);
    }

    // Rydder op, når klienten afbryder streamen, eller forbindelsen går tabt
    @Override
    public void onError(Throwable throwable) {
        auctionStreamRegistry.unregister(connection);
        connection.markClosed();
    }

    // Afslutter streamen, når klienten er færdig med at sende
    @Override
    public void onCompleted() {
        auctionStreamRegistry.unregister(connection);
        connection.complete();
    }
}
