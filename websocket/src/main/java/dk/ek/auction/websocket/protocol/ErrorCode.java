package dk.ek.auction.websocket.protocol;

// Fejlkoderne i ERROR-beskeder. Kommentaren ud for hver kode er den tilsvarende gRPC-status
public enum ErrorCode {
    INVALID_MESSAGE,    // INVALID_ARGUMENT
    UNKNOWN_TYPE,       // UNIMPLEMENTED
    AUCTION_NOT_FOUND,  // NOT_FOUND
    BIDDER_NOT_FOUND,   // NOT_FOUND
    NOT_JOINED,         // FAILED_PRECONDITION
    AUCTION_NOT_OPEN,   // FAILED_PRECONDITION
    BID_TOO_LOW,        // FAILED_PRECONDITION
    INTERNAL_ERROR      // INTERNAL
}
