package org.example.collaborativefileeditor.collaborationservice.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Component
public class DocumentServiceClient {

    private final WebClient webClient;

    public DocumentServiceClient(@Value("${document-service.url}") String baseUrl) {
        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    public Mono<Void> saveVersion(UUID docId, String content, UUID userId, String jwt) {
        return webClient.post()
                .uri("/api/documents/{id}/versions", docId)
                .header("Authorization", "Bearer " + jwt)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(new SaveVersionBody(content))
                .retrieve()
                .toBodilessEntity()
                .then();
    }

    private record SaveVersionBody(String content) {}
}
