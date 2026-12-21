package com.whitequantex.security;

import com.whitequantex.auth.service.UserSessionService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = SecurityConfigTest.TestEndpointsController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        SecurityConfigTest.SecurityStubConfig.class,
        SecurityConfigTest.TestEndpointsController.class
})
class SecurityConfigTest {

    private static final String TEST_SECRET = "test-only-hs256-signing-key-at-least-32-bytes";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @TestConfiguration
    static class SecurityStubConfig {
        @Bean
        JwtTokenService jwtTokenService() {
            return new JwtTokenService(TEST_SECRET, 60_000);
        }

        @Bean
        UserSessionService userSessionService() {
            return new UserSessionService(null, null, null) {
                @Override
                public boolean isSessionActive(String token) {
                    return token != null && !token.isBlank();
                }

                @Override
                public void touchSession(String token) {
                    // no-op for unit slice test
                }
            };
        }
    }

    @TestConfiguration
    @RestController
    static class TestEndpointsController {
        @GetMapping("/actuator/health")
        String health() {
            return "UP";
        }

        @GetMapping("/actuator/health/liveness")
        String liveness() {
            return "UP";
        }

        @GetMapping("/actuator/health/readiness")
        String readiness() {
            return "UP";
        }

        @GetMapping("/actuator/metrics")
        String metrics() {
            return "metrics";
        }

        @GetMapping("/api/markets/ping")
        String marketPing() {
            return "pong";
        }

        @GetMapping("/api/market/sync")
        String marketRead() {
            return "read";
        }

        @PostMapping("/api/market/sync")
        String marketPost() {
            return "posted";
        }

        @PutMapping("/api/market/sync")
        String marketPut() {
            return "put";
        }

        @DeleteMapping("/api/market/sync")
        String marketDelete() {
            return "deleted";
        }

        @GetMapping("/api/companies/item")
        String companyRead() {
            return "company";
        }

        @PostMapping("/api/companies/item")
        String companyPost() {
            return "posted";
        }

        @PutMapping("/api/companies/item")
        String companyPut() {
            return "put";
        }

        @DeleteMapping("/api/companies/item")
        String companyDelete() {
            return "deleted";
        }

        @GetMapping("/api/auth/me")
        String me() {
            return "me";
        }

        @PostMapping("/api/trading/buy")
        String buy() {
            return "bought";
        }

        @GetMapping("/api/admin/stats")
        String adminStats() {
            return "stats";
        }
    }

    private String issueToken(String role) {
        return jwtTokenService.generateToken(UUID.randomUUID(), "user@example.com", role);
    }

    @Test
    void publicEndpoints_return200WithoutAuth() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
        mockMvc.perform(get("/api/markets/ping")).andExpect(status().isOk());
        mockMvc.perform(get("/api/market/sync")).andExpect(status().isOk());
        mockMvc.perform(get("/api/companies/item")).andExpect(status().isOk());
    }

    @Test
    void publicReadPrefixes_requireAuthForMutations() throws Exception {
        mockMvc.perform(post("/api/market/sync").with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/market/sync").with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/market/sync").with(csrf())).andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/companies/item").with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/companies/item").with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/companies/item").with(csrf())).andExpect(status().isUnauthorized());

        String bearerToken = issueToken("INVESTOR");
        mockMvc.perform(post("/api/market/sync")
                .header("Authorization", "Bearer " + bearerToken))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/companies/item")
                .header("Authorization", "Bearer " + bearerToken))
                .andExpect(status().isOk());
    }

    @Test
    void protectedEndpoints_return401WithoutAuth() throws Exception {
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/stats")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/metrics")).andExpect(status().isUnauthorized());
    }

    @Test
    void adminEndpoints_return403ForInvestorAnd200ForAdmin() throws Exception {
        String investorToken = issueToken("INVESTOR");
        mockMvc.perform(get("/api/admin/stats")
                .header("Authorization", "Bearer " + investorToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/actuator/metrics")
                .header("Authorization", "Bearer " + investorToken))
                .andExpect(status().isForbidden());

        String adminToken = issueToken("ADMIN");
        mockMvc.perform(get("/api/admin/stats")
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/actuator/metrics")
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void cookieAuthPost_requiresCsrfToken() throws Exception {
        String cookieToken = issueToken("INVESTOR");
        Cookie authCookie = new Cookie("wq_auth_token", cookieToken);

        mockMvc.perform(post("/api/trading/buy")
                .cookie(authCookie)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/trading/buy")
                .cookie(authCookie)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isOk());
    }

    @Test
    void bearerAuthPost_bypassesCsrfAndReturns200() throws Exception {
        String bearerToken = issueToken("INVESTOR");

        mockMvc.perform(post("/api/trading/buy")
                .header("Authorization", "Bearer " + bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isOk());
    }

    @Test
    void jwtTokenService_rejectsBlankOrShortSecrets() {
        assertThrows(IllegalStateException.class, () -> new JwtTokenService("", 60_000));
        assertThrows(IllegalStateException.class, () -> new JwtTokenService("too-short", 60_000));
    }
}
