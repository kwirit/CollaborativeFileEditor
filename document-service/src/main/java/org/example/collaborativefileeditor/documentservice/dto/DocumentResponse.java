package org.example.collaborativefileeditor.documentservice.dto;

import java.time.Instant;
import java.util.UUID;

public record DocumentResponse(
        UUID id,
        String title,
        String content,
        UUID ownerId,
        int currentVersion,
        Instant createdAt,
        Instant updatedAt
) {}
