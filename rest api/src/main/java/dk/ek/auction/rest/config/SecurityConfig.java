package dk.ek.auction.rest.config;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import dk.ek.auction.rest.repository.AccountRepository;
import dk.ek.auction.rest.security.AccessTokenValidator;
import dk.ek.auction.rest.security.TokenRevocationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.authorization.*;
import org.springframework.security.oauth2.server.authorization.client.*;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configurers.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.oauth2.server.authorization.settings.*;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Configuration
@EnableWebSecurity
public class SecurityConfig {
    // Beskytter OAuth2-protokollens endpoints
    @Bean
    @Order(1)
    public SecurityFilterChain authorizationServerChain(HttpSecurity httpSecurity) throws Exception {
        OAuth2AuthorizationServerConfigurer authorizationServer = OAuth2AuthorizationServerConfigurer.authorizationServer();
        httpSecurity.securityMatcher(authorizationServer.getEndpointsMatcher())
                .with(authorizationServer, Customizer.withDefaults())
                .authorizeHttpRequests(authorize -> authorize.anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions.defaultAuthenticationEntryPointFor(
                        new LoginUrlAuthenticationEntryPoint("/login"), new MediaTypeRequestMatcher(MediaType.TEXT_HTML)));
        return httpSecurity.build();
    }

    // Beskytter kataloget med stateless bearer-tokens og scopes
    @Bean
    @Order(2)
    public SecurityFilterChain apiChain(HttpSecurity httpSecurity) throws Exception {
        httpSecurity.securityMatcher("/api/v1", "/api/v1/**")
                .csrf(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/logout").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1", "/api/v1/**").hasAuthority("SCOPE_catalog.read")
                        .requestMatchers(HttpMethod.POST, "/api/v1/items").hasAuthority("SCOPE_catalog.write")
                        .requestMatchers(HttpMethod.PUT, "/api/v1/items/*").hasAuthority("SCOPE_catalog.write")
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/items/*").hasAuthority("SCOPE_catalog.write")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(resourceServer -> resourceServer.jwt(Customizer.withDefaults()))
                .headers(headers -> headers.contentSecurityPolicy(policy -> policy.policyDirectives("default-src 'none'; frame-ancestors 'none'")));
        return httpSecurity.build();
    }

    // Tilbyder en browserbaseret loginformular med CSRF-beskyttelse
    @Bean
    @Order(3)
    public SecurityFilterChain browserChain(HttpSecurity httpSecurity) throws Exception {
        httpSecurity.authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/login", "/error").permitAll().anyRequest().denyAll())
                .formLogin(Customizer.withDefaults())
                .headers(headers -> headers.contentSecurityPolicy(policy -> policy.policyDirectives(
                        "default-src 'none'; style-src 'self' 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'")));
        return httpSecurity.build();
    }

    // Henter brugere og deres adgangskodehash fra databasen
    @Bean
    public UserDetailsService userDetailsService(AccountRepository accountRepository) {
        return username -> accountRepository.findByUsername(username)
                .map(account -> User.withUsername(account.username()).password(account.passwordHash()).roles("USER").build())
                .orElseThrow(() -> new UsernameNotFoundException("Ukendt bruger"));
    }

    // Opretter adgangskodehashning
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // Registrerer den offentlige OAuth2-klient med PKCE
    @Bean
    public RegisteredClientRepository registeredClientRepository(@Value("${rest.redirect-uri}") String redirectUri) {
        RegisteredClient.Builder client = RegisteredClient.withId(UUID.randomUUID().toString())
                .clientId("auction-postman")
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://oauth.pstmn.io/v1/callback")
                .redirectUri("https://oauth.pstmn.io/v1/browser-callback")
                .redirectUri("http://127.0.0.1:18080/callback")
                .scope("catalog.read").scope("catalog.write")
                .clientSettings(ClientSettings.builder().requireProofKey(true).requireAuthorizationConsent(false).build())
                .tokenSettings(TokenSettings.builder().accessTokenTimeToLive(Duration.ofMinutes(15)).build());
        if (!redirectUri.isBlank()) {
            client.redirectUri(redirectUri);
        }
        return new InMemoryRegisteredClientRepository(client.build());
    }

    // Opbevarer aktive OAuth2-autorisationer i processen
    @Bean
    public OAuth2AuthorizationService authorizationService() {
        return new InMemoryOAuth2AuthorizationService();
    }

    // Konfigurerer tokenets udsteder
    @Bean
    public AuthorizationServerSettings authorizationServerSettings(@Value("${rest.issuer}") String issuer) {
        return AuthorizationServerSettings.builder().issuer(issuer).build();
    }

    // Genererer et lokalt RSA-nøglepar ved opstart
    @Bean
    public RSAKey signingKey() throws NoSuchAlgorithmException {
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
        keyPairGenerator.initialize(2048);
        KeyPair keyPair = keyPairGenerator.generateKeyPair();
        return new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
                .privateKey((RSAPrivateKey) keyPair.getPrivate()).keyID(UUID.randomUUID().toString()).build();
    }

    // Udstiller de nødvendige nøgler til OAuth2-serveren
    @Bean
    public JWKSource<SecurityContext> jwkSource(RSAKey signingKey) {
        return new ImmutableJWKSet<>(new JWKSet(signingKey));
    }

    // Validerer signatur, udsteder, levetid og revocation
    @Bean
    public JwtDecoder jwtDecoder(RSAKey signingKey, @Value("${rest.issuer}") String issuer,
                                TokenRevocationService revocationService,
                                OAuth2AuthorizationService authorizationService) throws JOSEException {
        NimbusJwtDecoder jwtDecoder = NimbusJwtDecoder.withPublicKey(signingKey.toRSAPublicKey()).build();
        jwtDecoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer),
                new AccessTokenValidator(revocationService, authorizationService)));
        return jwtDecoder;
    }

    // Tilføjer brugerens fælles ID og API-målgruppe til access token
    @Bean
    public OAuth2TokenCustomizer<JwtEncodingContext> tokenCustomizer(AccountRepository accountRepository) {
        return context -> {
            if (OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
                long userId = accountRepository.findByUsername(context.getPrincipal().getName())
                        .orElseThrow(() -> new IllegalStateException("Brugerkontoen findes ikke")).userId();
                context.getClaims().audience(List.of("auction-rest")).claim("user_id", Long.toString(userId));
            }
        };
    }
}
