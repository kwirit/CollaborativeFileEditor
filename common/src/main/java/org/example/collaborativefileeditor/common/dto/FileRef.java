package org.example.collaborativefileeditor.common.dto;

public record FileRef(
        String key,
        String fileName,
        long fileSize,
        String mimeType
) {}
