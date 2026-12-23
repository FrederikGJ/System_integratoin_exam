package dk.ek.auction.graphql.pagination;

import java.util.List;
import java.util.function.ToLongFunction;

import dk.ek.auction.graphql.config.GraphqlApiProperties;
import dk.ek.auction.graphql.error.ApiException;
import dk.ek.auction.graphql.error.ErrorCode;
import dk.ek.auction.graphql.model.Connection;
import dk.ek.auction.graphql.model.Edge;
import dk.ek.auction.graphql.model.PageInfo;
import dk.ek.auction.graphql.validation.InputValidator;

import org.springframework.stereotype.Component;

// Cursor-pagination for sellers og auctions: validerer argumenterne og bygger siden
@Component
public class Paginator {

    // Tegnet står efter ESCAPE i repositoriernes ILIKE, så % og _ fra klienten bliver søgt som almindelige tegn
    private static final char LIKE_ESCAPE_CHARACTER = '!';

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAXIMUM_SEARCH_LENGTH = 100;
    private static final String MATCH_EVERYTHING_PATTERN = "%";
    private static final long BEFORE_FIRST_ID = 0;

    private final int maximumPageSize;

    // Modtager den største tilladte sidestørrelse fra indstillingerne
    public Paginator(GraphqlApiProperties graphqlApiProperties) {
        this.maximumPageSize = graphqlApiProperties.maximumPageSize();
    }

    // Validerer search, first og after og samler dem til én sideforespørgsel
    public PageRequest createPageRequest(String search, Integer first, String after) {
        int pageSize = first == null ? DEFAULT_PAGE_SIZE : first;
        if (pageSize < 1 || pageSize > maximumPageSize) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "first skal være mellem 1 og " + maximumPageSize);
        }
        long afterId = after == null ? BEFORE_FIRST_ID : CursorCodec.decode(after);
        return new PageRequest(createSearchPattern(search), afterId, pageSize);
    }

    // Bygger siden ud af rækkerne fra databasen. Er der flere rækker end sidens størrelse, findes der en næste side
    public <T> Connection<T> createConnection(List<T> rows, PageRequest pageRequest, int totalCount,
            ToLongFunction<T> idReader) {
        boolean hasNextPage = rows.size() > pageRequest.pageSize();
        List<Edge<T>> edges = rows.stream()
                .limit(pageRequest.pageSize())
                .map(row -> new Edge<>(CursorCodec.encode(idReader.applyAsLong(row)), row))
                .toList();
        String endCursor = edges.isEmpty() ? null : edges.getLast().cursor();
        return new Connection<>(totalCount, new PageInfo(hasNextPage, endCursor), edges);
    }

    // Laver mønstret til ILIKE. Uden søgetekst matcher mønstret alle rækker
    private String createSearchPattern(String search) {
        if (search == null || search.isBlank()) {
            return MATCH_EVERYTHING_PATTERN;
        }
        String searchText = InputValidator.requireText("search", search, MAXIMUM_SEARCH_LENGTH);
        return "%" + escapeLikeWildcards(searchText) + "%";
    }

    // Sætter escape-tegnet foran %, _ og escape-tegnet selv, så de ikke virker som jokertegn
    private String escapeLikeWildcards(String searchText) {
        StringBuilder escapedText = new StringBuilder();
        for (char character : searchText.toCharArray()) {
            if (character == '%' || character == '_' || character == LIKE_ESCAPE_CHARACTER) {
                escapedText.append(LIKE_ESCAPE_CHARACTER);
            }
            escapedText.append(character);
        }
        return escapedText.toString();
    }
}
