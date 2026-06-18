package org.example.collaborativefileeditor.documentservice.service;

import org.example.collaborativefileeditor.documentservice.dto.*;
import org.example.collaborativefileeditor.documentservice.model.Document;
import org.example.collaborativefileeditor.documentservice.model.DocumentVersion;
import org.example.collaborativefileeditor.documentservice.repository.DocumentRepository;
import org.example.collaborativefileeditor.documentservice.repository.DocumentVersionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.UUID;

@Service
public class DocumentService {

    private final DocumentRepository documentRepository;
    private final DocumentVersionRepository documentVersionRepository;
    private final DocumentEventPublisher eventPublisher;

    public DocumentService(DocumentRepository documentRepository,
                           DocumentVersionRepository documentVersionRepository,
                           DocumentEventPublisher eventPublisher) {
        this.documentRepository = documentRepository;
        this.documentVersionRepository = documentVersionRepository;
        this.eventPublisher = eventPublisher;
    }

    public Mono<DocumentResponse> create(CreateDocumentRequest request, UUID ownerId) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();

        Document doc = new Document(id, request.title() != null ? request.title() : "Untitled",
                ownerId, 1, now, now);

        DocumentVersion version = new DocumentVersion(null, id, "", 1, ownerId, now);

        return documentRepository.save(doc)
                .then(documentVersionRepository.save(version))
                .thenReturn(toResponse(doc));
    }

    public Mono<DocumentResponse> getById(UUID id) {
        return documentRepository.findById(id)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .map(this::toResponse);
    }

    public Mono<String> getContent(UUID id) {
        return documentRepository.findById(id)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMap(doc -> documentVersionRepository
                        .findTopByDocumentIdOrderByVersionDesc(doc.getId()))
                .map(DocumentVersion::getContent);
    }

    public Flux<DocumentResponse> listByOwner(UUID ownerId) {
        return documentRepository.findByOwnerIdOrderByUpdatedAtDesc(ownerId)
                .map(this::toResponse);
    }

    public Mono<DocumentResponse> update(UUID id, String title, UUID userId) {
        return documentRepository.findById(id)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMap(doc -> {
                    doc.setTitle(title);
                    doc.setUpdatedAt(Instant.now());
                    return documentRepository.save(doc);
                })
                .map(this::toResponse);
    }

    public Mono<DocumentVersionResponse> saveVersion(UUID documentId, String content, UUID createdBy) {
        return documentRepository.findById(documentId)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMap(doc -> {
                    int nextVersion = doc.getCurrentVersion() + 1;
                    Instant now = Instant.now();

                    DocumentVersion version = new DocumentVersion(null, documentId, content, nextVersion, createdBy, now);
                    doc.setCurrentVersion(nextVersion);
                    doc.setUpdatedAt(now);

                    return documentVersionRepository.save(version)
                            .flatMap(savedVersion -> documentRepository.save(doc)
                                    .thenReturn(new DocumentVersionResponse(
                                            savedVersion.getId(), nextVersion, now)));
                });
    }

    private DocumentResponse toResponse(Document doc) {
        return new DocumentResponse(
                doc.getId(), doc.getTitle(), doc.getOwnerId(),
                doc.getCurrentVersion(), doc.getCreatedAt(), doc.getUpdatedAt());
    }
}
