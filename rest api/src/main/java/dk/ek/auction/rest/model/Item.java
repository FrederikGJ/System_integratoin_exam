package dk.ek.auction.rest.model;

import org.springframework.hateoas.server.core.Relation;
import java.time.OffsetDateTime;

@Relation(itemRelation = "item", collectionRelation = "items")
public record Item(long id, long sellerId, long categoryId, String title,
                   String description, long startingPriceOre,
                   OffsetDateTime createdAt, OffsetDateTime updatedAt) { }
