package dk.ek.auction.graphql.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import dk.ek.auction.graphql.model.Auction;
import dk.ek.auction.graphql.model.Connection;
import dk.ek.auction.graphql.pagination.PageRequest;
import dk.ek.auction.graphql.pagination.Paginator;
import dk.ek.auction.graphql.repository.AuctionRepository;

import org.springframework.stereotype.Service;

@Service
public class AuctionService {

    private final AuctionRepository auctionRepository;
    private final Paginator paginator;

    // Modtager repository og pagination fra Spring
    public AuctionService(AuctionRepository auctionRepository, Paginator paginator) {
        this.auctionRepository = auctionRepository;
        this.paginator = paginator;
    }

    // Henter én side af auktioner, der matcher søgningen, sammen med det samlede antal
    public Connection<Auction> findAuctions(String search, Integer first, String after) {
        PageRequest pageRequest = paginator.createPageRequest(search, first, after);
        List<Auction> auctions = auctionRepository.findPage(pageRequest);
        int totalCount = auctionRepository.count(pageRequest.searchPattern());
        return paginator.createConnection(auctions, pageRequest, totalCount, Auction::id);
    }

    // Henter flere auktioner på én gang og returnerer dem med id som nøgle
    public Map<Long, Auction> findAuctionsById(Collection<Long> auctionIds) {
        return auctionRepository.findByIds(auctionIds).stream()
                .collect(Collectors.toMap(Auction::id, Function.identity()));
    }
}
