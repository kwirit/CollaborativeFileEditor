package org.example.collaborativefileeditor.documentservice.service;

import org.example.collaborativefileeditor.documentservice.dto.DocumentEvent;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.UUID;

@Component
public class DocumentEventPublisher {

    private final Sinks.Many<DocumentEvent> sink = Sinks.many().multicast().directBestEffort();

    public Flux<DocumentEvent> getEvents(UUID documentId) {
        return sink.asFlux().filter(e -> e.documentId().equals(documentId));
    }

    public void publish(DocumentEvent event) {
        sink.tryEmitNext(event);
    }
}
