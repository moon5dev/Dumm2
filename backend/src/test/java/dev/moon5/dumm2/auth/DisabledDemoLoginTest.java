package dev.moon5.dumm2.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {"dumm2.demo-password=", "spring.datasource.url=jdbc:h2:mem:dumm2-no-login"})
@AutoConfigureMockMvc
class DisabledDemoLoginTest {
    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Test
    void blankPasswordLeavesNoDemoAccountAndPublicReadsStillWork() throws Exception {
        mvc.perform(get("/api/session"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loginEnabled").value(false));
        mvc.perform(get("/api/board/posts")).andExpect(status().isOk());

        var session = new MockHttpSession();
        var csrf = mvc.perform(get("/api/csrf").session(session))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        var token = json.readTree(csrf).path("token").asText();
        mvc.perform(post("/api/login")
                        .session(session)
                        .header("X-CSRF-TOKEN", token)
                        .param("username", "demo")
                        .param("password", "test-fixture-password"))
                .andExpect(status().isUnauthorized());
    }
}
