package org.example.collaborativefileeditor.documentservice.repository;

import org.example.collaborativefileeditor.documentservice.model.DocumentCollaborator;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

import java.util.UUID;

@Repository
public interface DocumentCollaboratorRepository extends ReactiveCrudRepository<DocumentCollaborator, Long> {
    Flux<DocumentCollaborator> findByDocumentId(UUID documentId);
    Flux<DocumentCollaborator> findByUserId(UUID userId);
}
