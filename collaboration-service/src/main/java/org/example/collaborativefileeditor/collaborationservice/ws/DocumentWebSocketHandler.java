package org.example.collaborativefileeditor.collaborationservice.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.collaborativefileeditor.collaborationservice.service.CollaborationService;
import org.example.collaborativefileeditor.collaborationservice.service.DocumentServiceClient;
import org.example.collaborativefileeditor.collaborationservice.session.SessionManager;
import org.example.collaborativefileeditor.common.security.JwtUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.socket.WebSocketHandler;
import org.springframework.web.reactive.socket.WebSocketMessage;
import org.springframework.web.reactive.socket.WebSocketSession;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

@Component
public class DocumentWebSocketHandler implements WebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(DocumentWebSocketHandler.class);

    private final CollaborationService collaborationService;
    private final DocumentServiceClient documentClient;
    private final SessionManager sessionManager;
    private final JwtUtil jwtUtil;
    private final ObjectMapper objectMapper;

    public DocumentWebSocketHandler(CollaborationService collaborationService,
                                    DocumentServiceClient documentClient,
                                    SessionManager sessionManager,
                                    JwtUtil jwtUtil,
                                    ObjectMapper objectMapper) {
        this.collaborationService = collaborationService;
        this.documentClient = documentClient;
        this.sessionManager = sessionManager;
        this.jwtUtil = jwtUtil;
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> handle(WebSocketSession session) {
        String docId = extractDocId(session);
        String token = extractToken(session);

        if (docId == null || token == null) {
            log.warn("Missing docId or token, closing session");
            return session.close();
        }

        return jwtUtil.validateToken(token).flatMap(userId -> {
            String uid = userId.toString();
            Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();

            sessionManager.register(docId, uid, sink::tryEmitNext);

            return joinSession(session, docId, uid, token, sink);
        }).onErrorResume(e -> {
            log.warn("JWT validation failed: {}", e.getMessage());
            return session.close();
        });
    }

    private Mono<Void> joinSession(WebSocketSession session, String docId, String uid,
                                   String token, Sinks.Many<String> sink) {
        return documentClient.getContent(UUID.fromString(docId), token)
                .flatMap(content -> {
                    collaborationService.updateContent(docId, content);
                    return documentClient.getCurrentVersion(UUID.fromString(docId), token)
                            .map(version -> {
                                collaborationService.updateVersion(docId, version);
                                return new DocumentState(content, version);
                            });
                })
                .defaultIfEmpty(new DocumentState("", 0))
                .flatMap(state -> streamMessages(session, docId, uid, token, state, sink));
    }

    private Mono<Void> streamMessages(WebSocketSession session, String docId, String uid,
                                      String token, DocumentState state, Sinks.Many<String> sink) {
        try {
            String docState = objectMapper.writeValueAsString(
                    new CollaborationMessage("DOC_STATE", state.version, null,
                            null, null, null, state.content));
            sink.tryEmitNext(docState);
        } catch (Exception e) {
            log.error("Failed to send initial state", e);
        }

        Mono<Void> input = session.receive()
                .map(WebSocketMessage::getPayloadAsText)
                .flatMap(text -> handleMessage(session, docId, uid, text, token, sink))
                .then();

        Mono<Void> output = session.send(
                sink.asFlux().map(session::textMessage)
        );

        return Mono.when(input, output)
                .doFinally(sig -> {
                    log.info("Session closed: doc={} user={}", docId, uid);
                    sessionManager.unregister(docId, uid);
                });
    }

    private Mono<Void> handleMessage(WebSocketSession session, String docId, String userId,
                                      String text, String jwt, Sinks.Many<String> sink) {
        try {
            CollaborationMessage msg = objectMapper.readValue(text, CollaborationMessage.class);
            if (msg.type() == null) return Mono.empty();

            return switch (msg.type()) {
                case "EDIT" -> collaborationService.handleEdit(docId, userId, msg, jwt, sink);
                case "CURSOR" -> {
                    collaborationService.handleCursor(docId, userId, msg);
                    yield Mono.empty();
                }
                case "PING" -> {
                    try {
                        String pong = objectMapper.writeValueAsString(
                                new CollaborationMessage("PONG", null, null, null, null, null));
                        sink.tryEmitNext(pong);
                    } catch (Exception e) {
                        log.error("Failed to serialize PONG", e);
                    }
                    yield Mono.empty();
                }
                default -> {
                    log.warn("Unknown message type: {}", msg.type());
                    yield Mono.empty();
                }
            };
        } catch (Exception e) {
            log.error("Failed to parse message: {}", text, e);
            return Mono.empty();
        }
    }

    private String extractDocId(WebSocketSession session) {
        String path = session.getHandshakeInfo().getUri().getPath();
        String[] parts = path.split("/");
        return parts.length > 0 ? parts[parts.length - 1] : null;
    }

    private String extractToken(WebSocketSession session) {
        String query = session.getHandshakeInfo().getUri().getQuery();
        if (query != null && query.startsWith("token=")) {
            return query.substring(6);
        }
        return null;
    }

    private record DocumentState(String content, int version) {}
}
