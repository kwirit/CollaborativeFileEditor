package org.example.collaborativefileeditor.documentservice.service;

import org.example.collaborativefileeditor.documentservice.dto.*;
import org.example.collaborativefileeditor.documentservice.model.Document;
import org.example.collaborativefileeditor.documentservice.model.DocumentCollaborator;
import org.example.collaborativefileeditor.documentservice.model.DocumentFile;
import org.example.collaborativefileeditor.documentservice.model.DocumentVersion;
import org.example.collaborativefileeditor.documentservice.repository.DocumentCollaboratorRepository;
import org.example.collaborativefileeditor.documentservice.repository.DocumentFileRepository;
import org.example.collaborativefileeditor.documentservice.repository.DocumentRepository;
import org.example.collaborativefileeditor.documentservice.repository.DocumentVersionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class DocumentService {

    private final DocumentRepository documentRepository;
    private final DocumentVersionRepository documentVersionRepository;
    private final DocumentCollaboratorRepository collaboratorRepository;
    private final DocumentFileRepository documentFileRepository;
    private final DocumentEventPublisher eventPublisher;

    public DocumentService(DocumentRepository documentRepository,
                           DocumentVersionRepository documentVersionRepository,
                           DocumentCollaboratorRepository collaboratorRepository,
                           DocumentFileRepository documentFileRepository,
                           DocumentEventPublisher eventPublisher) {
        this.documentRepository = documentRepository;
        this.documentVersionRepository = documentVersionRepository;
        this.collaboratorRepository = collaboratorRepository;
        this.documentFileRepository = documentFileRepository;
        this.eventPublisher = eventPublisher;
    }

    public Mono<DocumentResponse> create(CreateDocumentRequest request, UUID ownerId) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        String content = request.content() != null ? request.content() : "";

        Document doc = new Document(id, request.title() != null ? request.title() : "Untitled",
                ownerId, 1, now, now);

        DocumentVersion version = new DocumentVersion(null, id, content, 1, ownerId, now);

        return documentRepository.save(doc)
                .then(documentVersionRepository.save(version))
                .thenReturn(toResponse(doc, content));
    }

    public Mono<DocumentResponse> getById(UUID id, UUID userId) {
        return documentRepository.findById(id)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMap(doc -> checkAccess(doc, userId).thenReturn(doc))
                .flatMap(doc -> getContent(id, userId)
                        .defaultIfEmpty("")
                        .map(c -> toResponse(doc, c)));
    }

    public Mono<String> getContent(UUID id, UUID userId) {
        return documentRepository.findById(id)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMap(doc -> checkAccess(doc, userId).thenReturn(doc))
                .flatMap(doc -> documentVersionRepository
                        .findTopByDocumentIdOrderByVersionDesc(doc.getId()))
                .map(DocumentVersion::getContent);
    }

    public Flux<DocumentResponse> listForUser(UUID userId) {
        Flux<DocumentResponse> owned = documentRepository.findByOwnerIdOrderByUpdatedAtDesc(userId)
                .flatMap(doc -> getContent(doc.getId(), userId)
                        .defaultIfEmpty("")
                        .map(c -> toResponse(doc, c)));
        Flux<DocumentResponse> shared = collaboratorRepository.findByUserId(userId)
                .collectList()
                .flatMapMany(collaborators -> {
                    List<UUID> docIds = collaborators.stream()
                            .map(DocumentCollaborator::getDocumentId)
                            .collect(Collectors.toList());
                    if (docIds.isEmpty()) return Flux.empty();
                    return documentRepository.findByIdIn(docIds)
                            .flatMap(doc -> getContent(doc.getId(), userId)
                                    .defaultIfEmpty("")
                                    .map(c -> toResponse(doc, c)));
                });
        return Flux.concat(owned, shared)
                .distinct(DocumentResponse::id);
    }

    public Mono<DocumentResponse> update(UUID id, String title, String content, UUID userId) {
        return documentRepository.findById(id)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMap(doc -> checkAccess(doc, userId).thenReturn(doc))
                .flatMap(doc -> {
                    doc.setTitle(title);
                    doc.setUpdatedAt(Instant.now());
                    Mono<Document> saveDoc = documentRepository.save(doc);
                    if (content != null) {
                        int nextVersion = doc.getCurrentVersion() + 1;
                        Instant now = Instant.now();
                        DocumentVersion version = new DocumentVersion(null, id, content, nextVersion, userId, now);
                        doc.setCurrentVersion(nextVersion);
                        return documentVersionRepository.save(version)
                                .then(documentRepository.save(doc))
                                .map(d -> d);
                    }
                    return saveDoc;
                })
                .flatMap(doc -> getContent(id, userId)
                        .defaultIfEmpty("")
                        .map(c -> toResponse(doc, c)));
    }

    public Mono<DocumentVersionResponse> saveVersion(UUID documentId, String content, UUID createdBy) {
        return documentRepository.findById(documentId)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMap(doc -> checkAccess(doc, createdBy).thenReturn(doc))
                .flatMap(doc -> {
                    int nextVersion = doc.getCurrentVersion() + 1;
                    Instant now = Instant.now();

                    DocumentVersion version = new DocumentVersion(null, documentId, content, nextVersion, createdBy, now);
                    doc.setCurrentVersion(nextVersion);
                    doc.setUpdatedAt(now);

                    return documentVersionRepository.save(version)
                            .flatMap(savedVersion -> documentRepository.save(doc)
                                    .thenReturn(new DocumentVersionResponse(
                                            savedVersion.getId(), nextVersion, content, now)));
                });
    }

    public Flux<DocumentVersionResponse> getVersionHistory(UUID documentId, UUID userId) {
        return documentRepository.findById(documentId)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMapMany(doc -> checkAccess(doc, userId).thenMany(
                        documentVersionRepository.findByDocumentIdOrderByVersionDesc(documentId)
                                .map(v -> new DocumentVersionResponse(
                                        v.getId(), v.getVersion(), v.getContent(), v.getCreatedAt()))
                ));
    }

    public Mono<DocumentVersionResponse> getVersion(UUID documentId, int version, UUID userId) {
        return documentRepository.findById(documentId)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMap(doc -> checkAccess(doc, userId).thenReturn(doc))
                .flatMap(doc -> documentVersionRepository.findByDocumentIdAndVersion(documentId, version))
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Version not found")))
                .map(v -> new DocumentVersionResponse(v.getId(), v.getVersion(), v.getContent(), v.getCreatedAt()));
    }

    public Mono<CollaboratorResponse> addCollaborator(UUID documentId, UUID userId, String role, UUID requesterId) {
        return documentRepository.findById(documentId)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMap(doc -> {
                    if (!doc.getOwnerId().equals(requesterId)) {
                        return Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN, "Only owner can add collaborators"));
                    }
                    DocumentCollaborator collab = new DocumentCollaborator(null, documentId, userId, role, Instant.now());
                    return collaboratorRepository.save(collab)
                            .map(c -> new CollaboratorResponse(c.getId(), c.getDocumentId(), c.getUserId(), c.getRole(), c.getAddedAt()));
                });
    }

    public Mono<Void> removeCollaborator(UUID documentId, UUID userId, UUID requesterId) {
        return documentRepository.findById(documentId)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMap(doc -> {
                    if (!doc.getOwnerId().equals(requesterId)) {
                        return Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN, "Only owner can remove collaborators"));
                    }
                    return collaboratorRepository.findByDocumentId(documentId)
                            .filter(c -> c.getUserId().equals(userId))
                            .next()
                            .switchIfEmpty(Mono.error(
                                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Collaborator not found")))
                            .flatMap(c -> collaboratorRepository.delete(c));
                });
    }

    public Flux<CollaboratorResponse> listCollaborators(UUID documentId, UUID userId) {
        return documentRepository.findById(documentId)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMapMany(doc -> checkAccess(doc, userId).thenMany(
                        collaboratorRepository.findByDocumentId(documentId)
                                .map(c -> new CollaboratorResponse(c.getId(), c.getDocumentId(), c.getUserId(), c.getRole(), c.getAddedAt()))
                ));
    }

    public Mono<FileAttachmentResponse> attachFile(UUID documentId, String fileKey, String fileName,
                                                     long fileSize, String mimeType, UUID userId) {
        return documentRepository.findById(documentId)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMap(doc -> checkAccess(doc, userId).thenReturn(doc))
                .flatMap(doc -> {
                    DocumentFile file = new DocumentFile(null, documentId, fileKey, fileName,
                            fileSize, mimeType, userId, Instant.now());
                    return documentFileRepository.save(file);
                })
                .map(f -> new FileAttachmentResponse(f.getId(), f.getDocumentId(), f.getFileKey(),
                        f.getFileName(), f.getFileSize(), f.getMimeType(), f.getUploadedBy(), f.getUploadedAt()));
    }

    public Flux<FileAttachmentResponse> listFiles(UUID documentId, UUID userId) {
        return documentRepository.findById(documentId)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMapMany(doc -> checkAccess(doc, userId).thenMany(
                        documentFileRepository.findByDocumentIdOrderByUploadedAtDesc(documentId)
                                .map(f -> new FileAttachmentResponse(f.getId(), f.getDocumentId(), f.getFileKey(),
                                        f.getFileName(), f.getFileSize(), f.getMimeType(), f.getUploadedBy(), f.getUploadedAt()))
                ));
    }

    public Mono<Void> detachFile(UUID documentId, Long fileId, UUID userId) {
        return documentRepository.findById(documentId)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMap(doc -> checkAccess(doc, userId).thenReturn(doc))
                .flatMap(doc -> documentFileRepository.findById(fileId)
                        .switchIfEmpty(Mono.error(
                                new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found")))
                        .flatMap(file -> {
                            if (!doc.getOwnerId().equals(userId) && !file.getUploadedBy().equals(userId)) {
                                return Mono.error(new ResponseStatusException(
                                        HttpStatus.FORBIDDEN, "Only owner or uploader can remove files"));
                            }
                            return documentFileRepository.deleteByDocumentIdAndId(documentId, fileId);
                        }));
    }

    public Mono<Void> delete(UUID id, UUID userId) {
        return documentRepository.findById(id)
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found")))
                .flatMap(doc -> {
                    if (!doc.getOwnerId().equals(userId)) {
                        return Mono.error(new ResponseStatusException(
                                HttpStatus.FORBIDDEN, "Only owner can delete document"));
                    }
                    return documentVersionRepository.findByDocumentIdOrderByVersionDesc(id)
                            .collectList()
                            .flatMap(documentVersionRepository::deleteAll)
                            .then(collaboratorRepository.findByDocumentId(id)
                                    .collectList()
                                    .flatMap(collaboratorRepository::deleteAll))
                            .then(documentFileRepository.findByDocumentIdOrderByUploadedAtDesc(id)
                                    .collectList()
                                    .flatMap(documentFileRepository::deleteAll))
                            .then(documentRepository.deleteById(id));
                });
    }

    private Mono<Void> checkAccess(Document doc, UUID userId) {
        if (doc.getOwnerId().equals(userId)) {
            return Mono.empty();
        }
        return collaboratorRepository.findByDocumentId(doc.getId())
                .filter(c -> c.getUserId().equals(userId))
                .next()
                .switchIfEmpty(Mono.error(
                        new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied")))
                .then();
    }

    private DocumentResponse toResponse(Document doc, String content) {
        return new DocumentResponse(
                doc.getId(), doc.getTitle(), content, doc.getOwnerId(),
                doc.getCurrentVersion(), doc.getCreatedAt(), doc.getUpdatedAt());
    }
}
