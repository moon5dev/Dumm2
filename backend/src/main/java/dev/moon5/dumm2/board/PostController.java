package dev.moon5.dumm2.board;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/board/posts")
class PostController {
    record Created(long id) {}

    private final PostService posts;

    PostController(PostService posts) {
        this.posts = posts;
    }

    @GetMapping
    PostService.PostPage list(@RequestParam(defaultValue = "") @Size(max = 120) String q,
                              @RequestParam(defaultValue = "0") @Min(0) @Max(100000) int page) {
        return posts.list(q, page);
    }

    @GetMapping("/{id}")
    PostService.Detail detail(@PathVariable long id) {
        return posts.detail(id);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<Created> create(@Valid @ModelAttribute PostForm form,
                                   @RequestParam(required = false) List<MultipartFile> files,
                                   Principal principal) throws IOException {
        long id = posts.create(form, files == null ? List.of() : files, principal.getName());
        return ResponseEntity.created(URI.create("/api/board/posts/" + id)).body(new Created(id));
    }

    @PutMapping("/{id}")
    ResponseEntity<Void> edit(@PathVariable long id, @Valid @RequestBody PostForm form, Principal principal) {
        posts.edit(id, form, principal.getName());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable long id, Principal principal) {
        posts.delete(id, principal.getName());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/attachments/{attachmentId}")
    ResponseEntity<byte[]> download(@PathVariable long id, @PathVariable long attachmentId) {
        var file = posts.download(id, attachmentId);
        var disposition = ContentDisposition.attachment()
                .filename(file.name(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(file.content().length)
                .body(file.content());
    }
}
