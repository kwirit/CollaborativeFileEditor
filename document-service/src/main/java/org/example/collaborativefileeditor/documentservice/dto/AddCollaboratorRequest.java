package org.example.collaborativefileeditor.documentservice.dto;

import java.util.UUID;

public record AddCollaboratorRequest(UUID userId, String role) {}
