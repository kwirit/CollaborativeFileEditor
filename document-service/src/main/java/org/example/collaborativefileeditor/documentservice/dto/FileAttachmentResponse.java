package org.example.collaborativefileeditor.documentservice.dto;

import java.time.Instant;
import java.util.UUID;

public record FileAttachmentResponse(
        Long id,
        UUID documentId,
        String fileKey,
        String fileName,
        long fileSize,
        String mimeType,
        UUID uploadedBy,
        Instant uploadedAt
) {}
