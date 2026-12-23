package dk.ek.auction.rest.model;

import java.util.List;

public record PageResult<T>(List<T> content, PageQuery query, long totalElements) { }
