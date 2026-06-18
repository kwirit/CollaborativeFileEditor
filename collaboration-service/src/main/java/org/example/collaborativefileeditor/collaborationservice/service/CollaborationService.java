package org.example.collaborativefileeditor.collaborationservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.collaborativefileeditor.collaborationservice.session.SessionManager;
import org.example.collaborativefileeditor.collaborationservice.ws.CollaborationMessage;
import org.example.collaborativefileeditor.common.dto.EditOperation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.util.UUID;

@Component
public class CollaborationService {

    private static final Logger log = LoggerFactory.getLogger(CollaborationService.class);

    private final SessionManager sessionManager;
    private final DocumentServiceClient documentClient;
    private final ObjectMapper objectMapper;

    public CollaborationService(SessionManager sessionManager,
                                DocumentServiceClient documentClient,
                                ObjectMapper objectMapper) {
        this.sessionManager = sessionManager;
        this.documentClient = documentClient;
        this.objectMapper = objectMapper;
    }

    public Mono<Void> handleEdit(String docId, String userId, CollaborationMessage msg,
                                  String jwt, Sinks.Many<String> sink) {
        String opsText = msg.ops() != null ? msg.ops().toString() : "[]";
        log.info("EDIT doc={} user={} ops={}", docId, userId, opsText);

        String updatedContent = applyOperations(msg.ops());

        return documentClient.saveVersion(UUID.fromString(docId), updatedContent, UUID.fromString(userId), jwt)
                .then(Mono.fromRunnable(() -> {
                    try {
                        String docUpdate = objectMapper.writeValueAsString(
                                new CollaborationMessage("DOC_UPDATE", msg.version(), msg.ops(),
                                        null, null, userId));
                        sessionManager.broadcast(docId, docUpdate, userId);

                        String ack = objectMapper.writeValueAsString(
                                new CollaborationMessage("ACK", msg.version(), null, null, null, null));
                        sink.tryEmitNext(ack);
                    } catch (Exception e) {
                        log.error("Failed to serialize broadcast message", e);
                    }
                }));
    }

    public void handleCursor(String docId, String userId, CollaborationMessage msg) {
        sessionManager.updateCursor(docId, userId, msg.position() != null ? msg.position() : 0, "#" + userId.hashCode());
        try {
            String cursorSync = objectMapper.writeValueAsString(
                    new CollaborationMessage("CURSOR_SYNC", null, null, null,
                            sessionManager.getCursors(docId), null));
            sessionManager.broadcastAll(docId, cursorSync);
        } catch (Exception e) {
            log.error("Failed to serialize cursor sync", e);
        }
    }

    private String applyOperations(java.util.List<EditOperation> ops) {
        StringBuilder sb = new StringBuilder();
        if (ops != null) {
            for (EditOperation op : ops) {
                switch (op.type()) {
                    case INSERT -> sb.insert(Math.min(op.position(), sb.length()), op.text());
                    case DELETE -> {
                        int start = Math.min(op.position(), sb.length());
                        int end = Math.min(start + op.length(), sb.length());
                        sb.delete(start, end);
                    }
                }
            }
        }
        return sb.toString();
    }
}
