package org.example.collaborativefileeditor.collaborationservice.ws;

import reactor.core.publisher.Sinks;

public record MessageContext(
        String docId,
        String userId,
        CollaborationMessage message,
        String jwt,
        Sinks.Many<String> sink
) {}