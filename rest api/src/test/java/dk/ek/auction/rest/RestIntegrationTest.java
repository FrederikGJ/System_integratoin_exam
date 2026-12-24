package dk.ek.auction.rest;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Objects;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "REST_INTEGRATION_TESTS", matches = "true")
class RestIntegrationTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    private static final String REDIRECT_URI = "http://127.0.0.1:18080/callback";
    private static final String ITEM_JSON = """
            {"title":"Integrationstest","description":"Midlertidig vare","categoryId":1,"startingPriceOre":5000}
            """;

    // Tester det samlede OAuth2-, CRUD- og logoutforløb mod PostgreSQL og Redis
    @Test
    void verifiesOAuthCatalogAndLogout() throws Exception {
        String sellerToken = login("seller");
        String otherToken = login("david");
        String sellerAuthorization = "Bearer " + sellerToken;
        mockMvc.perform(get("/api/v1/items").header("Authorization", sellerAuthorization)
                        .param("search", "Laptop").param("page", "0").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$._links.self.href").exists());
        mockMvc.perform(get("/api/v1/categories/1").header("Authorization", sellerAuthorization))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/sellers/5").header("Authorization", sellerAuthorization))
                .andExpect(status().isOk());
        MvcResult created = mockMvc.perform(post("/api/v1/items").header("Authorization", sellerAuthorization)
                        .contentType(MediaType.APPLICATION_JSON).content(ITEM_JSON))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.sellerId").value(5)).andReturn();
        String itemPath = Objects.requireNonNull(created.getResponse().getHeader("Location"));
        mockMvc.perform(put(itemPath).header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON).content(ITEM_JSON))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(itemPath).header("Authorization", sellerAuthorization)
                        .contentType(MediaType.APPLICATION_JSON).content(ITEM_JSON.replace("5000", "6000")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.startingPriceOre").value(6000));
        mockMvc.perform(delete(itemPath).header("Authorization", sellerAuthorization))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(itemPath).header("Authorization", sellerAuthorization)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/items").header("Authorization", sellerAuthorization)
                        .param("search", "' OR 1=1 --"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.page.totalElements").value(0));
        mockMvc.perform(post("/api/v1/items").header("Authorization", sellerAuthorization)
                        .contentType(MediaType.APPLICATION_JSON).content(ITEM_JSON.replace("Integrationstest", "<script>")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/items").contentType(MediaType.APPLICATION_JSON).content(ITEM_JSON))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/login").param("username", "seller").param("password", "test-password-only"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", sellerAuthorization))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/items").header("Authorization", sellerAuthorization)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNoContent());
    }

    // Gennemfører login, authorization code og PKCE-tokenudveksling
    private String login(String username) throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/login").with(csrf())
                        .param("username", username).param("password", "test-password-only"))
                .andExpect(status().is3xxRedirection()).andReturn();
        MockHttpSession loginSession = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertNotNull(loginSession);
        String verifier = "integration-test-verifier-with-at-least-43-characters";
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        MvcResult authorization = mockMvc.perform(get("/oauth2/authorize").session(loginSession)
                        .queryParam("client_id", "auction-postman").queryParam("response_type", "code")
                        .queryParam("redirect_uri", REDIRECT_URI).queryParam("scope", "catalog.read catalog.write")
                        .queryParam("state", "integration-state").queryParam("code_challenge", challenge)
                        .queryParam("code_challenge_method", "S256"))
                .andExpect(status().is3xxRedirection()).andReturn();
        String location = Objects.requireNonNull(authorization.getResponse().getHeader("Location"));
        String code = UriComponentsBuilder.fromUriString(location).build().getQueryParams().getFirst("code");
        assertNotNull(code, location);
        MvcResult tokenResponse = mockMvc.perform(post("/oauth2/token")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("grant_type", "authorization_code").param("client_id", "auction-postman")
                        .param("redirect_uri", REDIRECT_URI).param("code", code).param("code_verifier", verifier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.access_token").exists()).andReturn();
        return objectMapper.readTree(tokenResponse.getResponse().getContentAsString()).get("access_token").asText();
    }
}
