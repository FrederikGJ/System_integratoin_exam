package dk.ek.auction.graphql.security;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

// Sætter sikkerhedsheadere på alle svar fra GraphQL-endpointet
@Component
public class SecurityHeadersFilter extends OncePerRequestFilter {

    // Svarene er ren JSON. Skulle en browser alligevel vise et svar som en side, forbyder politikken
    // den at køre scripts, hente noget som helst eller blive vist i en ramme på en anden side.
    private static final String CONTENT_SECURITY_POLICY_HEADER = "Content-Security-Policy";
    private static final String CONTENT_SECURITY_POLICY = "default-src 'none'; frame-ancestors 'none'; base-uri 'none'";
    // Forbyder browseren at gætte på, at et JSON-svar i virkeligheden er HTML.
    private static final String CONTENT_TYPE_OPTIONS_HEADER = "X-Content-Type-Options";
    private static final String NO_SNIFFING = "nosniff";
    // Svarene kan indeholde tokens og en brugers watchlist og må ikke gemmes i en cache.
    private static final String NO_STORE = "no-store";

    private final String graphQlPath;

    // Modtager stien til GraphQL-endpointet fra indstillingerne
    public SecurityHeadersFilter(@Value("${spring.graphql.http.path:/graphql}") String graphQlPath) {
        this.graphQlPath = graphQlPath;
    }

    // Springer filteret over for alt andet end GraphQL-endpointet. GraphiQL-siden skal kunne køre sine scripts
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !graphQlPath.equals(request.getServletPath());
    }

    // Sætter headerne, før resten af kæden skriver svaret
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        response.setHeader(CONTENT_SECURITY_POLICY_HEADER, CONTENT_SECURITY_POLICY);
        response.setHeader(CONTENT_TYPE_OPTIONS_HEADER, NO_SNIFFING);
        response.setHeader(HttpHeaders.CACHE_CONTROL, NO_STORE);
        filterChain.doFilter(request, response);
    }
}
