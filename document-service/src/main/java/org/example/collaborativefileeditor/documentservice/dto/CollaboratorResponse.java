package org.example.collaborativefileeditor.documentservice.dto;

import java.time.Instant;
import java.util.UUID;

public record CollaboratorResponse(
        Long id,
        UUID documentId,
        UUID userId,
        String role,
        Instant addedAt
) {}
