package dev.moon5.dumm2.board;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.CookieManager;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * MockMvc는 Tomcat의 multipart 크기 제한을 거치지 않는다. 실제 포트에 요청해 제한과 응답 본문을 함께 확인한다.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.servlet.multipart.max-file-size=1KB",
            "spring.datasource.url=jdbc:h2:mem:dumm2-upload-limit;DB_CLOSE_DELAY=-1"
        })
class UploadLimitTest {
    record Reply(int status, String body) {}

    @LocalServerPort
    int port;

    @Test
    void rejectsAnOversizedFileWithAProblemDetailBeforeSaving() {
        var http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        var client = RestClient.builder()
                .baseUrl("http://127.0.0.1:" + port)
                .requestFactory(new JdkClientHttpRequestFactory(http))
                .build();
        client.post()
                .uri("/api/login")
                .header("X-CSRF-TOKEN", csrf(client))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body("username=demo&password=test-fixture-password")
                .retrieve()
                .toBodilessEntity();

        var form = new LinkedMultiValueMap<String, Object>();
        form.add("title", "큰 첨부");
        form.add("body", "본문");
        form.add("files", new ByteArrayResource(new byte[2048]) {
            @Override
            public String getFilename() {
                return "large.bin";
            }
        });
        var reply = client.post()
                .uri("/api/board/posts")
                .header("X-CSRF-TOKEN", csrf(client))
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .exchange((request, response) -> new Reply(
                        response.getStatusCode().value(),
                        new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8)));

        assertThat(reply.status()).isEqualTo(413);
        assertThat(reply.body()).contains("파일당 5MB");
        var posts = client.get().uri("/api/board/posts?q=큰 첨부").retrieve().body(JsonNode.class);
        assertThat(posts.path("totalItems").asLong()).isZero();
    }

    private static String csrf(RestClient client) {
        return client.get()
                .uri("/api/csrf")
                .retrieve()
                .body(JsonNode.class)
                .path("token")
                .asText();
    }
}
