package dk.ek.auction.soap.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

public class SoapApiKeyFilter extends OncePerRequestFilter {

    private final byte[] expectedApiKey;

    // Initialiserer filteret med den konfigurerede API-nøgle
    public SoapApiKeyFilter(String apiKey) {
        if (apiKey.isBlank()) {
            throw new IllegalArgumentException(
                    "SOAP_API_KEY skal være angivet"
            );
        }

        this.expectedApiKey =
                apiKey.getBytes(StandardCharsets.UTF_8);
    }

    // Autentificerer klienten ved hjælp af API-nøglen
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String providedApiKey = request.getHeader("X-API-Key");

        if (providedApiKey != null && MessageDigest.isEqual(
                expectedApiKey,
                providedApiKey.getBytes(StandardCharsets.UTF_8)
        )) {
            var authentication =
                    UsernamePasswordAuthenticationToken.authenticated(
                            "soap-client",
                            null,
                            List.of(new SimpleGrantedAuthority(
                                    "ROLE_SOAP_CLIENT"
                            ))
                    );

            var securityContext =
                    SecurityContextHolder.createEmptyContext();

            securityContext.setAuthentication(authentication);
            SecurityContextHolder.setContext(securityContext);
        }

        filterChain.doFilter(request, response);
    }
}