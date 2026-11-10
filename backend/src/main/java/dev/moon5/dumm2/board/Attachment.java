package dev.moon5.dumm2.board;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;

@Entity
class Attachment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "post_id", nullable = false)
    Post post;

    @Column(nullable = false)
    String name;

    @Column(nullable = false)
    long byteSize;

    @Lob
    @Column(nullable = false)
    byte[] content;

    protected Attachment() {}

    Attachment(Post post, String name, byte[] content) {
        this.post = post;
        this.name = name;
        this.byteSize = content.length;
        this.content = content;
    }
}
