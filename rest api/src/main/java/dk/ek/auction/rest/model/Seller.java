package dk.ek.auction.rest.model;

import org.springframework.hateoas.server.core.Relation;

@Relation(itemRelation = "seller", collectionRelation = "sellers")
public record Seller(long id, String displayName, String description) { }
