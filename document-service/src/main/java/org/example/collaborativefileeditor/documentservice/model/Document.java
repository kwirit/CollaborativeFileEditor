package org.example.collaborativefileeditor.documentservice.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.domain.Persistable;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("documents")
public class Document implements Persistable<UUID> {

    @Id
    private UUID id;
    private String title;
    private UUID ownerId;
    private int currentVersion;
    private Instant createdAt;
    private Instant updatedAt;

    @Transient
    private boolean isNew;

    public Document() {
        this.isNew = true;
    }

    public Document(UUID id, String title, UUID ownerId, int currentVersion, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.title = title;
        this.ownerId = ownerId;
        this.currentVersion = currentVersion;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.isNew = true;
    }

    @Override
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    @Override
    public boolean isNew() { return isNew; }
    public void setNew(boolean isNew) { this.isNew = isNew; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public UUID getOwnerId() { return ownerId; }
    public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }

    public int getCurrentVersion() { return currentVersion; }
    public void setCurrentVersion(int currentVersion) { this.currentVersion = currentVersion; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
