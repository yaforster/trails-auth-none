package io.github.yaforster.trails.adapter.authnone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.yaforster.trails.app.services.UserProfileService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(classes = NoAuthTestApplication.class)
@AutoConfigureMockMvc
class NoAuthIntegrationTest {
    @Autowired
    private MockMvc http;
    @Autowired
    private UserProfileService profiles;

    @org.junit.jupiter.api.DisplayName("Should retain shared identity during async execution and redispatch")
    @Test
    void shouldRetainSharedIdentity_duringAsyncExecutionAndRedispatch() throws Exception {
        org.springframework.test.web.servlet.MvcResult result = http.perform(get("/api/async"))
                .andExpect(request().asyncStarted())
                .andReturn();
        http.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string("803e31d2-04dd-4c20-9ab7-9861a753f497"));
    }

    @org.junit.jupiter.api.DisplayName("Should allow every role protected operation without credentials or CSRF")
    @ParameterizedTest
    @CsvSource({"POST,/api/manage", "GET,/api/test-data", "POST,/api/execute", "DELETE,/user/manage",
            "POST,/api/report"})
    void shouldAllowEveryRoleProtectedOperation_withoutCredentialsOrCsrf(String method, String path) throws Exception {
        http.perform(request(HttpMethod.valueOf(method), path)).andExpect(status().isOk());
    }

    @org.junit.jupiter.api.DisplayName("Should use shared identity even with unusable credentials")
    @ParameterizedTest
    @CsvSource({"Bearer invalid", "Basic invalid"})
    void shouldUseSharedIdentity_evenWithUnusableCredentials(String authorization) throws Exception {
        http.perform(get("/user/profile").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("803e31d2-04dd-4c20-9ab7-9861a753f497"))
                .andExpect(jsonPath("$.links.update.method").value("PUT"));
    }

    @org.junit.jupiter.api.DisplayName("Should expose shared profile without login")
    @Test
    void shouldExposeSharedProfile_withoutLogin() throws Exception {
        http.perform(get("/user/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("803e31d2-04dd-4c20-9ab7-9861a753f497"));
    }

    @org.junit.jupiter.api.DisplayName("Should delete shared avatar without login")
    @Test
    void shouldDeleteSharedAvatar_withoutLogin() throws Exception {
        http.perform(delete("/user/profile/avatar")).andExpect(status().isNoContent());
        verify(profiles).deleteProfilePicture(UUID.fromString("803e31d2-04dd-4c20-9ab7-9861a753f497"));
    }

    @org.junit.jupiter.api.DisplayName("Should advertise unrestricted access and profiles")
    @Test
    void shouldAdvertiseUnrestrictedAccessAndProfiles() throws Exception {
        http.perform(get("/api/capabilities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'AUTHENTICATION_REQUIRED')].value").value("false"))
                .andExpect(jsonPath("$[?(@.name == 'USER_FEATURES_ACTIVE')].value").value("true"));
    }

    @org.junit.jupiter.api.DisplayName("Should preserve request validation")
    @Test
    void shouldPreserveRequestValidation() throws Exception {
        http.perform(put("/user/profile").contentType("application/json").content("{\"email\":\"invalid\"}"))
                .andExpect(status().isBadRequest());
    }

    @org.junit.jupiter.api.DisplayName("Should clear request identity after processing")
    @Test
    void shouldClearRequestIdentity_afterProcessing() throws Exception {
        http.perform(get("/user/profile")).andExpect(status().isOk());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @org.junit.jupiter.api.DisplayName("Should allow browser preflight")
    @Test
    void shouldAllowBrowserPreflight() throws Exception {
        http.perform(options("/api/manage").header("Origin", "http://localhost:4200")
                .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"));
    }
}
