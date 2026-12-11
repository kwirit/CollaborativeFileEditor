package org.example.collaborativefileeditor.documentservice.service;

import org.example.collaborativefileeditor.documentservice.dto.CollaboratorResponse;
import org.example.collaborativefileeditor.documentservice.dto.DocumentResponse;
import org.example.collaborativefileeditor.documentservice.dto.FileAttachmentResponse;
import org.example.collaborativefileeditor.documentservice.model.Document;
import org.example.collaborativefileeditor.documentservice.model.DocumentCollaborator;
import org.example.collaborativefileeditor.documentservice.repository.DocumentCollaboratorRepository;
import org.example.collaborativefileeditor.documentservice.repository.DocumentFileRepository;
import org.example.collaborativefileeditor.documentservice.repository.DocumentRepository;
import org.example.collaborativefileeditor.documentservice.repository.DocumentVersionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocumentServiceTest {

    private final DocumentRepository documentRepository = mock(DocumentRepository.class);
    private final DocumentVersionRepository documentVersionRepository = mock(DocumentVersionRepository.class);
    private final DocumentCollaboratorRepository collaboratorRepository = mock(DocumentCollaboratorRepository.class);
    private final DocumentFileRepository documentFileRepository = mock(DocumentFileRepository.class);
    private final DocumentEventPublisher eventPublisher = mock(DocumentEventPublisher.class);

    private final DocumentService service = new DocumentService(
            documentRepository, documentVersionRepository, collaboratorRepository,
            documentFileRepository, eventPublisher);

    private Document document(UUID id, UUID ownerId, String title) {
        Instant now = Instant.now();
        return new Document(id, title, ownerId, 1, now, now);
    }

    @Test
    void getById_whenDocumentNotFound_throwsResponseStatusException() {
        UUID id = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(documentRepository.findById(id)).thenReturn(Mono.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.getById(id, userId).block());

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void getById_whenUserHasNoAccess_throwsResponseStatusException() {
        UUID id = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID strangerId = UUID.randomUUID();
        when(documentRepository.findById(id)).thenReturn(Mono.just(document(id, ownerId, "Title")));
        when(collaboratorRepository.findByDocumentId(id)).thenReturn(Flux.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.getById(id, strangerId).block());

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void getById_whenOwner_returnsDocument() {
        UUID id = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        when(documentRepository.findById(id)).thenReturn(Mono.just(document(id, ownerId, "Title")));

        DocumentResponse response = service.getById(id, ownerId).block();

        assertNotNull(response);
        assertEquals(id, response.id());
        assertEquals(ownerId, response.ownerId());
        assertEquals("Title", response.title());
    }

    @Test
    void getById_whenCollaborator_returnsDocument() {
        UUID id = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID collaboratorId = UUID.randomUUID();
        when(documentRepository.findById(id)).thenReturn(Mono.just(document(id, ownerId, "Title")));
        DocumentCollaborator collaborator = new DocumentCollaborator(1L, id, collaboratorId, "EDITOR", Instant.now());
        when(collaboratorRepository.findByDocumentId(id)).thenReturn(Flux.just(collaborator));

        DocumentResponse response = service.getById(id, collaboratorId).block();

        assertNotNull(response);
        assertEquals(id, response.id());
    }

    @Test
    void getContent_whenDocumentNotFound_throwsResponseStatusException() {
        UUID id = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(documentRepository.findById(id)).thenReturn(Mono.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.getContent(id, userId).block());

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void getContent_whenUserHasNoAccess_throwsResponseStatusException() {
        UUID id = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID strangerId = UUID.randomUUID();
        when(documentRepository.findById(id)).thenReturn(Mono.just(document(id, ownerId, "Title")));
        when(collaboratorRepository.findByDocumentId(id)).thenReturn(Flux.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.getContent(id, strangerId).block());

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void update_whenDocumentNotFound_throwsResponseStatusException() {
        UUID id = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(documentRepository.findById(id)).thenReturn(Mono.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.update(id, "New title", userId).block());

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void attachFile_whenDocumentNotFound_throwsResponseStatusException() {
        UUID id = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(documentRepository.findById(id)).thenReturn(Mono.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.attachFile(id, "key", "file.txt", 10L, "text/plain", userId).block());

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void attachFile_whenNoAccess_throwsResponseStatusException() {
        UUID id = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID strangerId = UUID.randomUUID();
        when(documentRepository.findById(id)).thenReturn(Mono.just(document(id, ownerId, "Title")));
        when(collaboratorRepository.findByDocumentId(id)).thenReturn(Flux.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.attachFile(id, "key", "file.txt", 10L, "text/plain", strangerId).block());

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void listCollaborators_whenAccessAllowed_returnsCollaborators() {
        UUID id = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID collaboratorId = UUID.randomUUID();
        when(documentRepository.findById(id)).thenReturn(Mono.just(document(id, ownerId, "Title")));
        DocumentCollaborator collaborator = new DocumentCollaborator(1L, id, collaboratorId, "EDITOR", Instant.now());
        when(collaboratorRepository.findByDocumentId(id)).thenReturn(Flux.just(collaborator));

        CollaboratorResponse response = service.listCollaborators(id, collaboratorId).blockLast();

        assertNotNull(response);
        assertEquals(collaboratorId, response.userId());
    }

    @Test
    void attachFile_whenOwnerAndFileFound_returnsAttachment() {
        UUID id = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        when(documentRepository.findById(id)).thenReturn(Mono.just(document(id, ownerId, "Title")));
        org.example.collaborativefileeditor.documentservice.model.DocumentFile file =
                new org.example.collaborativefileeditor.documentservice.model.DocumentFile(
                        1L, id, "key", "file.txt", 10L, "text/plain", ownerId, Instant.now());
        when(documentFileRepository.save(any())).thenReturn(Mono.just(file));

        FileAttachmentResponse response =
                service.attachFile(id, "key", "file.txt", 10L, "text/plain", ownerId).block();

        assertNotNull(response);
        assertEquals("file.txt", response.fileName());
        assertEquals(10L, response.fileSize());
    }
}