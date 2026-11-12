package dev.moon5.dumm2.board;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
class PostService {
    private static final int PAGE_SIZE = 10;
    private static final int MAX_FILES = 5;

    record Summary(Long id, String title, String author, Instant createdAt) {}

    record PostPage(List<Summary> items, int page, int totalPages, long totalItems) {}

    record Detail(
            Long id,
            String title,
            String body,
            String author,
            Instant createdAt,
            List<PostRepository.AttachmentInfo> attachments) {}

    // 레코드의 equals는 배열을 내용이 아니라 참조로 비교한다. Download는 응답 본문으로 넘기기만 하고 비교하지 않는다.
    @SuppressWarnings("ArrayRecordComponent")
    record Download(String name, byte[] content) {}

    private final PostRepository posts;
    private final AttachmentRepository attachments;

    PostService(PostRepository posts, AttachmentRepository attachments) {
        this.posts = posts;
        this.attachments = attachments;
    }

    PostPage list(String query, int page) {
        var pageable = PageRequest.of(page, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "id"));
        Page<Summary> result = posts.findByTitleContainingIgnoreCase(query.strip(), pageable);
        return new PostPage(result.getContent(), result.getNumber(), result.getTotalPages(), result.getTotalElements());
    }

    Detail detail(long id) {
        Post post = findPost(id);
        return new Detail(post.id, post.title, post.body, post.author, post.createdAt, posts.findAttachmentInfo(id));
    }

    @Transactional(rollbackFor = IOException.class)
    long create(PostForm form, List<MultipartFile> files, String author) throws IOException {
        if (files.size() > MAX_FILES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "첨부파일은 최대 5개까지 등록할 수 있습니다.");
        }
        var post = new Post(form, author);
        for (MultipartFile file : files) {
            post.attach(safeFilename(file.getOriginalFilename()), file.getBytes());
        }
        return posts.save(post).id;
    }

    @Transactional
    void edit(long id, PostForm form, String author) {
        findOwnedPost(id, author).edit(form);
    }

    @Transactional
    void delete(long id, String author) {
        posts.delete(findOwnedPost(id, author));
    }

    Download download(long postId, long attachmentId) {
        Attachment attachment = attachments
                .findByIdAndPostId(attachmentId, postId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "첨부파일이 없습니다."));
        return new Download(attachment.name, attachment.content);
    }

    private Post findPost(long id) {
        return posts.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "게시글이 없습니다."));
    }

    private Post findOwnedPost(long id, String author) {
        Post post = findPost(id);
        if (!post.author.equals(author)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "작성자만 글을 수정하거나 삭제할 수 있습니다.");
        }
        return post;
    }

    private String safeFilename(String original) {
        if (original == null) {
            return "attachment";
        }
        String path = original.replace('\\', '/');
        String name = path.substring(path.lastIndexOf('/') + 1)
                .replaceAll("\\p{Cntrl}", "")
                .strip();
        if (name.isBlank() || name.equals(".") || name.equals("..")) {
            return "attachment";
        }
        if (name.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "첨부파일 이름은 255자 이하여야 합니다.");
        }
        return name;
    }
}
