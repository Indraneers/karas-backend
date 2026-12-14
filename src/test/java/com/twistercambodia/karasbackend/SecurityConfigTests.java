package com.twistercambodia.karasbackend;

import com.twistercambodia.karasbackend.storage.config.MinioConfig;
import com.twistercambodia.karasbackend.storage.service.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Runs the production {@code SecurityConfig} (it is disabled under the "test" profile used elsewhere)
 * with bearer tokens decoded by a stub, so the Keycloak role mapping is exercised end to end.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = {KarasBackendApplication.class})
@WebAppConfiguration
@TestPropertySource(
        locations = "classpath:application.properties",
        properties = "allowed.origin=http://localhost:5173"
)
@ActiveProfiles("security-test")
public class SecurityConfigTests {
    private static final String ALLOWED_ORIGIN = "http://localhost:5173";

    @Autowired
    private WebApplicationContext webApplicationContext;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private MinioConfig minioConfig;

    @MockitoBean
    private StorageService storageService;

    private MockMvc mockMvc;

    private static Jwt jwt(Map<String, Object> claims) {
        Jwt.Builder builder = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("user-1")
                .claim("preferred_username", "cashier")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300));
        claims.forEach(builder::claim);
        return builder.build();
    }

    private static Map<String, Object> clientRoles(String... roles) {
        return Map.of("resource_access", Map.of("karas-frontend", Map.of("roles", List.of(roles))));
    }

    @BeforeEach
    public void setup() {
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(this.webApplicationContext)
                .apply(springSecurity())
                .build();

        when(jwtDecoder.decode("user")).thenReturn(jwt(clientRoles("ROLE_USER")));
        when(jwtDecoder.decode("other-role")).thenReturn(jwt(clientRoles("ROLE_VIEWER")));
        when(jwtDecoder.decode("realm-only")).thenReturn(jwt(Map.of("realm_access", Map.of("roles", List.of("ROLE_USER")))));
        when(jwtDecoder.decode("bad")).thenThrow(new BadJwtException("bad token"));
    }

    @Test
    void request_withoutToken_status401() throws Exception {
        this.mockMvc.perform(get("/customers?page=0"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void request_withInvalidToken_status401() throws Exception {
        this.mockMvc.perform(get("/customers?page=0").header(HttpHeaders.AUTHORIZATION, "Bearer bad"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void request_withUserClientRole_status200() throws Exception {
        this.mockMvc.perform(get("/customers?page=0").header(HttpHeaders.AUTHORIZATION, "Bearer user"))
                .andExpect(status().isOk());
    }

    @Test
    void request_withoutUserRole_status403() throws Exception {
        this.mockMvc.perform(get("/customers?page=0").header(HttpHeaders.AUTHORIZATION, "Bearer other-role"))
                .andExpect(status().isForbidden());
    }

    @Test
    void request_withoutClientRoles_status403() throws Exception {
        // realm roles alone are not enough; only karas-frontend client roles count
        this.mockMvc.perform(get("/customers?page=0").header(HttpHeaders.AUTHORIZATION, "Bearer realm-only"))
                .andExpect(status().isForbidden());
    }

    @Test
    void authMe_returnsUsernameAndRoles() throws Exception {
        this.mockMvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer user"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("cashier"))
                .andExpect(jsonPath("$.roles[0]").value("ROLE_USER"));
    }

    @Test
    void mutatingRequest_withoutToken_status401() throws Exception {
        this.mockMvc.perform(delete("/sales/GR-00000001"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void preflight_fromAllowedOrigin_isPermitted() throws Exception {
        this.mockMvc.perform(
                options("/sales")
                        .header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
        )
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED_ORIGIN));
    }

    @Test
    void preflight_fromOtherOrigin_isRejected() throws Exception {
        this.mockMvc.perform(
                options("/sales")
                        .header(HttpHeaders.ORIGIN, "https://evil.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
        )
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }
}
