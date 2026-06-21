package org.example.collaborativefileeditor.documentservice.repository;

import org.example.collaborativefileeditor.documentservice.model.DocumentFile;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
public interface DocumentFileRepository extends ReactiveCrudRepository<DocumentFile, Long> {
    Flux<DocumentFile> findByDocumentIdOrderByUploadedAtDesc(UUID documentId);
    Mono<Void> deleteByDocumentIdAndId(UUID documentId, Long id);
}
