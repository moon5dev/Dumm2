package dev.moon5.dumm2.board;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Version;

@Entity
class Post {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Version
    long version;

    @Column(nullable = false, length = 120)
    String title;

    @Column(nullable = false, length = 10000)
    String body;

    @Column(nullable = false, updatable = false)
    String author;

    @Column(nullable = false, updatable = false)
    Instant createdAt;

    @OneToMany(mappedBy = "post", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Attachment> attachments = new ArrayList<>();

    protected Post() {}

    Post(PostForm form, String author) {
        edit(form);
        this.author = author;
        createdAt = Instant.now();
    }

    void edit(PostForm form) {
        title = form.title().strip();
        body = form.body();
    }

    void attach(String name, byte[] content) {
        attachments.add(new Attachment(this, name, content));
    }
}
