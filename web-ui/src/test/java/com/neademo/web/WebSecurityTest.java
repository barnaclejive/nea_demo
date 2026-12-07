package com.neademo.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import com.neademo.web.api.ApiClient;
import com.neademo.web.api.ApiStatus;
import com.neademo.web.api.FleetStatus;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The API is mocked, so these tests need neither api-service nor MySQL. */
@SpringBootTest
@AutoConfigureMockMvc
class WebSecurityTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ApiClient api;

    @Test
    void homeRedirectsToLoginWhenSignedOut() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void loginPageIsPublicAndStyled() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sign in")))
                .andExpect(content().string(containsString("/webjars/bootstrap/")));
    }

    @Test
    void configuredUserCanSignInWithTheirRole() throws Exception {
        mvc.perform(formLogin().user("operator").password("operator123"))
                .andExpect(authenticated().withUsername("operator").withRoles("OPERATOR"));
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        mvc.perform(formLogin().user("admin").password("nope"))
                .andExpect(unauthenticated());
    }

    @Test
    void pagesShowTheSignedInUserAndRole() throws Exception {
        mvc.perform(get("/").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("admin")))
                .andExpect(content().string(containsString(">ADMIN<")))
                .andExpect(content().string(containsString("Sign out")));
    }

    @Test
    void statusPageShowsApiAndDatabaseStatus() throws Exception {
        when(api.status()).thenReturn(new ApiStatus(true, "api-service", Instant.now(), "web-ui",
                new ApiStatus.Database(true, "MySQL", "8.4.0")));

        mvc.perform(get("/status").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("MySQL 8.4.0")));
    }

    @Test
    void statusPageRedirectsToLoginWhenSignedOut() throws Exception {
        mvc.perform(get("/status"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void pagesStillRenderWhenApiIsDown() throws Exception {
        when(api.status()).thenReturn(ApiStatus.unreachable());
        when(api.fleetStatus()).thenReturn(FleetStatus.unavailable());

        mvc.perform(get("/status").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Unreachable")));
        mvc.perform(get("/").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("API unavailable")));
    }
}
