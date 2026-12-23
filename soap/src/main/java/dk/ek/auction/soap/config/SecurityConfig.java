package dk.ek.auction.soap.config;

import dk.ek.auction.soap.security.SoapApiKeyFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    // Konfigurerer adgangskontrol til SOAP-API'et
    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            @Value("${soap.security.api-key}") String apiKey
    ) throws Exception {

        http
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)

                .sessionManagement(session -> session
                        .sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        ))

                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(request ->
                                "GET".equals(request.getMethod())
                                        && request.getRequestURI().equals(
                                        request.getContextPath()
                                                + "/ws/payment.wsdl"
                                )
                        ).permitAll()

                        .requestMatchers(request ->
                                "POST".equals(request.getMethod())
                                        && request.getRequestURI().equals(
                                        request.getContextPath() + "/ws"
                                )
                        ).hasRole("SOAP_CLIENT")

                        .anyRequest().denyAll()
                )

                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(
                                (request, response, exception) ->
                                        response.setStatus(
                                                HttpServletResponse.SC_UNAUTHORIZED
                                        )
                        )
                )

                .addFilterBefore(
                        new SoapApiKeyFilter(apiKey),
                        UsernamePasswordAuthenticationFilter.class
                );

        return http.build();
    }
}