package org.example.collaborativefileeditor.documentservice.dto;

import java.util.UUID;

public record DocumentVersionRequest(String content, UUID createdBy) {}
