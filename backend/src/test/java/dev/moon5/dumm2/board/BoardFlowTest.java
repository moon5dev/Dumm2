package dev.moon5.dumm2.board;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class BoardFlowTest {
    private static final String POSTS = "/api/board/posts";

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    AttachmentRepository attachments;

    @Test
    void createsDownloadsEditsAndDeletesPostWithAttachments() throws Exception {
        var session = login();
        var csrf = csrf(session);
        byte[] content = "검사 기록".getBytes(StandardCharsets.UTF_8);
        var file = new MockMultipartFile("files", "C:\\fakepath\\검사.txt", "text/plain", content);

        String location = mvc.perform(multipart(POSTS)
                        .file(file)
                        .param("title", "검사 기록")
                        .param("body", "샘플 본문")
                        .session(session)
                        .header("X-CSRF-TOKEN", csrf))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getHeader(HttpHeaders.LOCATION);

        mvc.perform(get(POSTS).param("q", "검사"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].body").doesNotExist());

        var detail = mvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attachments[0].name").value("검사.txt"))
                .andExpect(jsonPath("$.attachments[0].byteSize").value(content.length))
                .andExpect(jsonPath("$.attachments[0].content").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();
        long fileId = json.readTree(detail).at("/attachments/0/id").asLong();

        mvc.perform(get(location + "/attachments/" + fileId))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("filename*=UTF-8''")))
                .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
                .andExpect(content().bytes(content));
        mvc.perform(get(POSTS + "/0/attachments/" + fileId)).andExpect(status().isNotFound());

        mvc.perform(put(location)
                        .session(session)
                        .header("X-CSRF-TOKEN", csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"수정한 기록","body":"수정한 본문"}
                                """))
                .andExpect(status().isNoContent());
        mvc.perform(get(location))
                .andExpect(jsonPath("$.title").value("수정한 기록"))
                .andExpect(jsonPath("$.attachments[0].id").value(fileId));

        mvc.perform(delete(location).session(session)).andExpect(status().isForbidden());
        mvc.perform(delete(location).session(session).header("X-CSRF-TOKEN", csrf))
                .andExpect(status().isNoContent());
        assertThat(attachments.findById(fileId)).isEmpty();
        mvc.perform(get(location + "/attachments/" + fileId)).andExpect(status().isNotFound());
    }

    @Test
    void rejectsAnonymousWritesAndTooManyAttachments() throws Exception {
        var anonymous = new MockHttpSession();
        mvc.perform(multipart(POSTS)
                        .session(anonymous)
                        .header("X-CSRF-TOKEN", csrf(anonymous))
                        .param("title", "anonymous")
                        .param("body", "body"))
                .andExpect(status().isUnauthorized());

        var session = login();
        var request = multipart(POSTS);
        for (int i = 1; i <= 6; i++) {
            request.file(new MockMultipartFile("files", i + ".txt", "text/plain", new byte[] {1}));
        }
        mvc.perform(request.session(session)
                        .header("X-CSRF-TOKEN", csrf(session))
                        .param("title", "six files")
                        .param("body", "body"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(POSTS).param("q", "six files"))
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    private MockHttpSession login() throws Exception {
        var session = new MockHttpSession();
        mvc.perform(post("/api/login")
                        .session(session)
                        .header("X-CSRF-TOKEN", csrf(session))
                        .param("username", "demo")
                        .param("password", "test-fixture-password"))
                .andExpect(status().isNoContent());
        return session;
    }

    private String csrf(MockHttpSession session) throws Exception {
        var response = mvc.perform(get("/api/csrf").session(session))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(response).path("token").asText();
    }
}
