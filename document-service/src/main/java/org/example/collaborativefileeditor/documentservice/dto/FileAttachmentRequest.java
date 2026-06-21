package org.example.collaborativefileeditor.documentservice.dto;

public record FileAttachmentRequest(
        String fileKey,
        String fileName,
        long fileSize,
        String mimeType
) {}
