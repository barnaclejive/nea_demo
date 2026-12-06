package com.neademo.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Runs without MySQL: the status endpoint reports the database as not connected
 * instead of failing, so these tests only exercise API-key security.
 */
@SpringBootTest(properties = {
        "app.security.api-clients.test-client=test-key",
        "spring.datasource.url=jdbc:mysql://localhost:1/none",
        "spring.datasource.hikari.connection-timeout=250"
})
@AutoConfigureMockMvc
class ApiKeySecurityTest {

    @Autowired
    MockMvc mvc;

    @Test
    void rejectsRequestWithoutKey() throws Exception {
        mvc.perform(get("/api/v1/status"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void rejectsRequestWithWrongKey() throws Exception {
        mvc.perform(get("/api/v1/status").header("X-API-Key", "wrong"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void acceptsValidKeyAndIdentifiesTheClient() throws Exception {
        mvc.perform(get("/api/v1/status").header("X-API-Key", "test-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.service").value("api-service"))
                .andExpect(jsonPath("$.client").value("test-client"))
                .andExpect(jsonPath("$.database.connected").value(false));
    }

    @Test
    void unknownPathsAlsoRequireAKey() throws Exception {
        mvc.perform(get("/api/v1/anything-else"))
                .andExpect(status().isUnauthorized());
    }
}
