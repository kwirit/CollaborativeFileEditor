package org.example.collaborativefileeditor.documentservice.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("document_collaborators")
public class DocumentCollaborator {

    @Id
    private Long id;
    private UUID documentId;
    private UUID userId;
    private String role;
    private Instant addedAt;

    public DocumentCollaborator() {}

    public DocumentCollaborator(Long id, UUID documentId, UUID userId, String role, Instant addedAt) {
        this.id = id;
        this.documentId = documentId;
        this.userId = userId;
        this.role = role;
        this.addedAt = addedAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public UUID getDocumentId() { return documentId; }
    public void setDocumentId(UUID documentId) { this.documentId = documentId; }

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public Instant getAddedAt() { return addedAt; }
    public void setAddedAt(Instant addedAt) { this.addedAt = addedAt; }
}
