package dk.ek.auction.graphql.pagination;

// En valideret forespørgsel på én side: søgemønster til ILIKE, id'et siden starter efter, og sidens størrelse
public record PageRequest(String searchPattern, long afterId, int pageSize) {

    // Antal rækker, der hentes fra databasen: én mere end siden, så det kan ses, om der er en næste side
    public int rowLimit() {
        return pageSize + 1;
    }
}
