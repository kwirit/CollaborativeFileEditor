package org.example.collaborativefileeditor.documentservice.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("document_versions")
public class DocumentVersion {

    @Id
    private Long id;
    private UUID documentId;
    private String content;
    private int version;
    private UUID createdBy;
    private Instant createdAt;

    public DocumentVersion() {}

    public DocumentVersion(Long id, UUID documentId, String content, int version, UUID createdBy, Instant createdAt) {
        this.id = id;
        this.documentId = documentId;
        this.content = content;
        this.version = version;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public UUID getDocumentId() { return documentId; }
    public void setDocumentId(UUID documentId) { this.documentId = documentId; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }

    public UUID getCreatedBy() { return createdBy; }
    public void setCreatedBy(UUID createdBy) { this.createdBy = createdBy; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
