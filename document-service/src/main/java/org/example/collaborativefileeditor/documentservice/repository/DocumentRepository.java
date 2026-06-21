package org.example.collaborativefileeditor.documentservice.repository;

import org.example.collaborativefileeditor.documentservice.model.Document;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.UUID;

@Repository
public interface DocumentRepository extends ReactiveCrudRepository<Document, UUID> {
    Flux<Document> findByOwnerIdOrderByUpdatedAtDesc(UUID ownerId);
    Flux<Document> findByIdIn(List<UUID> ids);
}
