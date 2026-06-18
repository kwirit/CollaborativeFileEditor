package org.example.collaborativefileeditor.documentservice.repository;

import org.example.collaborativefileeditor.documentservice.model.DocumentVersion;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
public interface DocumentVersionRepository extends ReactiveCrudRepository<DocumentVersion, Long> {
    Mono<DocumentVersion> findTopByDocumentIdOrderByVersionDesc(UUID documentId);
}
