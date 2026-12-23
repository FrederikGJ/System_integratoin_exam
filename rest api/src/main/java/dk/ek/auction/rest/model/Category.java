package dk.ek.auction.rest.model;

import org.springframework.hateoas.server.core.Relation;

@Relation(itemRelation = "category", collectionRelation = "categories")
public record Category(long id, String name, String description) { }
