package org.example.collaborativefileeditor.documentservice.dto;

import java.time.Instant;

public record DocumentVersionResponse(Long id, int version, String content, Instant createdAt) {}
