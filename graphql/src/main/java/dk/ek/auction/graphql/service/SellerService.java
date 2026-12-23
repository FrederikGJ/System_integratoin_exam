package dk.ek.auction.graphql.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import dk.ek.auction.graphql.model.Connection;
import dk.ek.auction.graphql.model.Seller;
import dk.ek.auction.graphql.pagination.PageRequest;
import dk.ek.auction.graphql.pagination.Paginator;
import dk.ek.auction.graphql.repository.SellerRepository;
import dk.ek.auction.graphql.validation.InputValidator;

import org.springframework.stereotype.Service;

@Service
public class SellerService {

    private final SellerRepository sellerRepository;
    private final Paginator paginator;

    // Modtager repository og pagination fra Spring
    public SellerService(SellerRepository sellerRepository, Paginator paginator) {
        this.sellerRepository = sellerRepository;
        this.paginator = paginator;
    }

    // Henter én side af sælgere, der matcher søgningen, sammen med det samlede antal
    public Connection<Seller> findSellers(String search, Integer first, String after) {
        PageRequest pageRequest = paginator.createPageRequest(search, first, after);
        List<Seller> sellers = sellerRepository.findPage(pageRequest);
        int totalCount = sellerRepository.count(pageRequest.searchPattern());
        return paginator.createConnection(sellers, pageRequest, totalCount, Seller::id);
    }

    // Henter én sælger ud fra id, eller ingenting hvis sælgeren ikke findes
    public Optional<Seller> findSeller(String sellerId) {
        long parsedSellerId = InputValidator.parseId("id", sellerId);
        return sellerRepository.findByIds(List.of(parsedSellerId)).stream().findFirst();
    }

    // Henter flere sælgere på én gang og returnerer dem med id som nøgle
    public Map<Long, Seller> findSellersById(Collection<Long> sellerIds) {
        return sellerRepository.findByIds(sellerIds).stream()
                .collect(Collectors.toMap(Seller::id, Function.identity()));
    }
}
