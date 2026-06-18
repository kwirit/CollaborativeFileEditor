package org.example.collaborativefileeditor.documentservice.dto;

import java.util.UUID;

public record DocumentEvent(UUID documentId, int version, UUID updatedBy) {}
