package org.example.collaborativefileeditor.documentservice.controller;

import org.example.collaborativefileeditor.documentservice.dto.*;
import org.example.collaborativefileeditor.documentservice.security.JwtWebFilter;
import org.example.collaborativefileeditor.documentservice.service.DocumentEventPublisher;
import org.example.collaborativefileeditor.documentservice.service.DocumentService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentService documentService;
    private final DocumentEventPublisher eventPublisher;

    public DocumentController(DocumentService documentService,
                              DocumentEventPublisher eventPublisher) {
        this.documentService = documentService;
        this.eventPublisher = eventPublisher;
    }

    @PostMapping
    public Mono<DocumentResponse> create(@RequestBody CreateDocumentRequest request,
                                          ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.create(request, userId);
    }

    @GetMapping("/{id}")
    public Mono<DocumentResponse> getById(@PathVariable UUID id) {
        return documentService.getById(id);
    }

    @GetMapping("/{id}/content")
    public Mono<String> getContent(@PathVariable UUID id) {
        return documentService.getContent(id);
    }

    @GetMapping
    public Flux<DocumentResponse> listByOwner(ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.listByOwner(userId);
    }

    @PutMapping("/{id}")
    public Mono<DocumentResponse> update(@PathVariable UUID id,
                                          @RequestBody CreateDocumentRequest request,
                                          ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.update(id, request.title(), userId);
    }

    @PostMapping("/{id}/versions")
    public Mono<DocumentVersionResponse> saveVersion(@PathVariable UUID id,
                                                       @RequestBody DocumentVersionRequest request,
                                                       ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.saveVersion(id, request.content(), userId)
                .doOnSuccess(response -> {
                    DocumentEvent event = new DocumentEvent(id, response.version(), userId);
                    eventPublisher.publish(event);
                });
    }

    @GetMapping(value = "/{id}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<DocumentEvent> streamEvents(@PathVariable UUID id) {
        return eventPublisher.getEvents(id);
    }
}
