package dk.ek.auction.grpc.session;

import dk.ek.auction.grpc.protocol.BidStreamResponse;
import io.grpc.stub.StreamObserver;

// Én åben bud-stream. Sender beskeder til klienten, så flere tråde kan skrive uden at blande beskederne,
// for gRPC tillader kun én tråd ad gangen at sende på en stream
public class BidStreamConnection {

    private final StreamObserver<BidStreamResponse> responseObserver;
    private boolean closed;

    // Pakker gRPC's svar-observer ind
    public BidStreamConnection(StreamObserver<BidStreamResponse> responseObserver) {
        this.responseObserver = responseObserver;
    }

    // Sender en besked til klienten, hvis streamen stadig er åben
    public synchronized void send(BidStreamResponse response) {
        if (closed) {
            return;
        }
        try {
            responseObserver.onNext(response);
        } catch (RuntimeException exception) {
            // Klienten har afbrudt streamen. Der sendes ikke mere til den
            closed = true;
        }
    }

    // Afslutter streamen pænt fra serverens side, når klienten er færdig med at sende
    public synchronized void complete() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            responseObserver.onCompleted();
        } catch (RuntimeException exception) {
            // Klienten var allerede væk
        }
    }

    // Markerer streamen som lukket, når klienten har afbrudt den
    public synchronized void markClosed() {
        closed = true;
    }
}
