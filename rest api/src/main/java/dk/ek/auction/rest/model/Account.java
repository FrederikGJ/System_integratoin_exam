package dk.ek.auction.rest.model;

public record Account(long userId, String username, String passwordHash) { }
