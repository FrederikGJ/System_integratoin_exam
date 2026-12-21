package dk.ek.auction.graphql.model;

import java.util.List;

// En side af resultater. Bruges både til SellerConnection og AuctionConnection
public record Connection<T>(int totalCount, PageInfo pageInfo, List<Edge<T>> edges) {
}
