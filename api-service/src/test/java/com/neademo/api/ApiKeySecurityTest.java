package com.neademo.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
class ApiKeySecurityTest extends MySqlTest {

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
                .andExpect(jsonPath("$.database.connected").value(true));
    }

    @Test
    void unknownPathsAlsoRequireAKey() throws Exception {
        mvc.perform(get("/api/v1/anything-else"))
                .andExpect(status().isUnauthorized());
    }
}
