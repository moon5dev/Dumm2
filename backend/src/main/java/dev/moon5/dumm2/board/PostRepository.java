package dev.moon5.dumm2.board;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PostRepository extends JpaRepository<Post, Long> {
    Page<PostService.Summary> findByTitleContainingIgnoreCase(String title, Pageable pageable);

    @Query(
            "select a.id as id, a.name as name, a.byteSize as byteSize from Attachment a where a.post.id = :postId order by a.id")
    List<AttachmentInfo> findAttachmentInfo(long postId);

    interface AttachmentInfo {
        long getId();

        String getName();

        long getByteSize();
    }
}
