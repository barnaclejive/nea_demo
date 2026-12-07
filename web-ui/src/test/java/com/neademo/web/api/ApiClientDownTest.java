package com.neademo.web.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** The real ApiClient with nothing listening at the API's address (port 1 is never open). */
@SpringBootTest(properties = "app.api.base-url=http://localhost:1")
@AutoConfigureMockMvc
class ApiClientDownTest {

    @Autowired
    ApiClient api;

    @Autowired
    MockMvc mvc;

    @Test
    void statusCallsNeverThrow() {
        assertThat(api.fleetStatus().available()).isFalse();
        assertThat(api.fleetStatus().hasData()).isFalse();
        assertThat(api.status().reachable()).isFalse();
    }

    @Test
    void typedGetThrowsApiException() {
        assertThatThrownBy(() -> api.get("/farms", null, Map.class))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.status()).isZero());
    }

    @Test
    void pagesStillRender() throws Exception {
        mvc.perform(get("/").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("API unavailable")));
    }

    @Test
    void proxyAnswers503AsJson() throws Exception {
        mvc.perform(get("/ui/data/fleet/summary").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().json("{\"error\": \"API_UNAVAILABLE\"}"));
    }
}
