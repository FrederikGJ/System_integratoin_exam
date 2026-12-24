package dk.ek.auction.rest.model;

import dk.ek.auction.rest.exception.ApiException;
import org.springframework.http.HttpStatus;

public record PageQuery(String search, int page, int size) {

    // Validerer søgning og paginering
    public PageQuery {
        search = search == null ? "" : search.strip();
        if (search.length() > 100 || page < 0 || page > 1000000 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Ugyldig søgning eller paginering");
        }
    }

    // Beregner antallet af rækker der springes over
    public long offset() {
        return (long) page * size;
    }
}
