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
    public Mono<DocumentResponse> getById(@PathVariable UUID id,
                                           ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.getById(id, userId);
    }

    @GetMapping("/{id}/content")
    public Mono<String> getContent(@PathVariable UUID id,
                                    ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.getContent(id, userId);
    }

    @GetMapping
    public Flux<DocumentResponse> listForUser(ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.listForUser(userId);
    }

    @PutMapping("/{id}")
    public Mono<DocumentResponse> update(@PathVariable UUID id,
                                          @RequestBody CreateDocumentRequest request,
                                          ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.update(id, request.title(), request.content(), userId);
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

    @GetMapping("/{id}/versions")
    public Flux<DocumentVersionResponse> getVersionHistory(@PathVariable UUID id,
                                                            ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.getVersionHistory(id, userId);
    }

    @GetMapping("/{id}/versions/{version}")
    public Mono<DocumentVersionResponse> getVersion(@PathVariable UUID id,
                                                      @PathVariable int version,
                                                      ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.getVersion(id, version, userId);
    }

    @GetMapping(value = "/{id}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<DocumentEvent> streamEvents(@PathVariable UUID id,
                                             ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.getById(id, userId)
                .thenMany(eventPublisher.getEvents(id));
    }

    @PostMapping("/{id}/collaborators")
    public Mono<CollaboratorResponse> addCollaborator(@PathVariable UUID id,
                                                       @RequestBody AddCollaboratorRequest request,
                                                       ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.addCollaborator(id, request.userId(), request.role(), userId);
    }

    @DeleteMapping("/{id}/collaborators/{userId}")
    public Mono<Void> removeCollaborator(@PathVariable UUID id,
                                          @PathVariable UUID userId,
                                          ServerWebExchange exchange) {
        UUID requesterId = JwtWebFilter.getUserId(exchange);
        return documentService.removeCollaborator(id, userId, requesterId);
    }

    @GetMapping("/{id}/collaborators")
    public Flux<CollaboratorResponse> listCollaborators(@PathVariable UUID id,
                                                          ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.listCollaborators(id, userId);
    }

    @PostMapping("/{id}/files")
    public Mono<FileAttachmentResponse> attachFile(@PathVariable UUID id,
                                                    @RequestBody FileAttachmentRequest request,
                                                    ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.attachFile(id, request.fileKey(), request.fileName(),
                request.fileSize(), request.mimeType(), userId);
    }

    @GetMapping("/{id}/files")
    public Flux<FileAttachmentResponse> listFiles(@PathVariable UUID id,
                                                   ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.listFiles(id, userId);
    }

    @DeleteMapping("/{id}/files/{fileId}")
    public Mono<Void> detachFile(@PathVariable UUID id,
                                  @PathVariable Long fileId,
                                  ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.detachFile(id, fileId, userId);
    }

    @DeleteMapping("/{id}")
    public Mono<Void> delete(@PathVariable UUID id,
                              ServerWebExchange exchange) {
        UUID userId = JwtWebFilter.getUserId(exchange);
        return documentService.delete(id, userId);
    }
}
