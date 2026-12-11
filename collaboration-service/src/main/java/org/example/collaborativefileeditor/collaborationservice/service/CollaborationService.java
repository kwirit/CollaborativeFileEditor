package org.example.collaborativefileeditor.collaborationservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.collaborativefileeditor.collaborationservice.ot.OperationalTransform;
import org.example.collaborativefileeditor.collaborationservice.session.SessionManager;
import org.example.collaborativefileeditor.collaborationservice.ws.CollaborationMessage;
import org.example.collaborativefileeditor.common.dto.EditOperation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class CollaborationService {

    private static final Logger log = LoggerFactory.getLogger(CollaborationService.class);
    static final int MAX_HISTORY = 100;

    private final SessionManager sessionManager;
    private final DocumentServiceClient documentClient;
    private final ObjectMapper objectMapper;
    private final Map<String, String> documentContent = new ConcurrentHashMap<>();
    private final Map<String, Integer> documentVersion = new ConcurrentHashMap<>();
    private final Map<String, List<HistoryEntry>> operationHistory = new ConcurrentHashMap<>();

    public CollaborationService(SessionManager sessionManager,
                                DocumentServiceClient documentClient,
                                ObjectMapper objectMapper) {
        this.sessionManager = sessionManager;
        this.documentClient = documentClient;
        this.objectMapper = objectMapper;
    }

    public Mono<Void> handleEdit(String docId, String userId, CollaborationMessage msg,
                                  String jwt, Sinks.Many<String> sink) {
        int clientVersion = msg.version() != null ? msg.version() : 0;
        log.info("EDIT doc={} user={} version={} ops={}", docId, userId, clientVersion, msg.ops());

        return documentClient.getCurrentVersion(UUID.fromString(docId), jwt)
                .onErrorResume(e -> Mono.just(documentVersion.getOrDefault(docId, 0)))
                .flatMap(dbVersion -> {
                    int currentVersion = documentVersion.getOrDefault(docId, dbVersion);

                    List<EditOperation> initialOps = msg.ops();
                    if (initialOps == null || initialOps.isEmpty()) {
                        return Mono.empty();
                    }

                    List<EditOperation> opsToApply = resolveOpsToApply(docId, initialOps, clientVersion, currentVersion);

                    String currentContent = documentContent.get(docId);
                    if (currentContent == null) {
                        return documentClient.getContent(UUID.fromString(docId), jwt)
                                .flatMap(content -> applyAndSave(docId, userId, opsToApply, content,
                                        currentVersion, jwt, sink));
                    }
                    return applyAndSave(docId, userId, opsToApply, currentContent,
                            currentVersion, jwt, sink);
                });
    }

    private List<EditOperation> resolveOpsToApply(String docId, List<EditOperation> initialOps,
                                                  int clientVersion, int currentVersion) {
        if (clientVersion >= currentVersion) {
            return initialOps;
        }
        List<EditOperation> againstOps = collectHistory(docId, clientVersion);
        if (againstOps.isEmpty()) {
            return initialOps;
        }
        log.info("Transforming {} ops from version {} to {} against {} history ops",
                initialOps.size(), clientVersion, currentVersion, againstOps.size());
        return OperationalTransform.transform(initialOps, againstOps);
    }

    private Mono<Void> applyAndSave(String docId, String userId, List<EditOperation> opsToApply,
                                     String currentContent, int currentVersion,
                                     String jwt, Sinks.Many<String> sink) {
        String updatedContent = applyOperations(currentContent, opsToApply);
        int newVersion = currentVersion + 1;

        documentContent.put(docId, updatedContent);
        documentVersion.put(docId, newVersion);
        addHistory(docId, newVersion, opsToApply, userId);

        return documentClient.saveVersion(UUID.fromString(docId), updatedContent, UUID.fromString(userId), jwt)
                .then(Mono.fromRunnable(() -> {
                    try {
                        String docUpdate = objectMapper.writeValueAsString(
                                new CollaborationMessage("DOC_UPDATE", newVersion, opsToApply,
                                        null, null, userId, updatedContent));
                        sessionManager.broadcastAll(docId, docUpdate);

                        String ack = objectMapper.writeValueAsString(
                                new CollaborationMessage("ACK", newVersion, null, null, null, null, null));
                        sink.tryEmitNext(ack);
                    } catch (Exception e) {
                        log.error("Failed to serialize broadcast message", e);
                    }
                }));
    }

    private List<EditOperation> collectHistory(String docId, int sinceVersion) {
        List<HistoryEntry> history = operationHistory.get(docId);
        if (history == null) return List.of();

        List<EditOperation> all = new ArrayList<>();
        for (HistoryEntry entry : history) {
            if (entry.version() > sinceVersion && entry.ops() != null) {
                all.addAll(entry.ops());
            }
        }
        return all;
    }

    private void addHistory(String docId, int version, List<EditOperation> ops, String userId) {
        List<HistoryEntry> history = operationHistory.computeIfAbsent(docId, k -> new ArrayList<>());
        history.add(new HistoryEntry(version, ops, userId));
        if (history.size() > MAX_HISTORY) {
            history.remove(0);
        }
    }

    public void handleCursor(String docId, String userId, CollaborationMessage msg) {
        int pos = msg.position() != null ? msg.position() : 0;
        sessionManager.updateCursor(docId, userId, pos, "#" + Integer.toHexString(userId.hashCode()).substring(0, 6));
        try {
            String cursorSync = objectMapper.writeValueAsString(
                    new CollaborationMessage("CURSOR_SYNC", null, null, null,
                            sessionManager.getCursors(docId), null, null));
            sessionManager.broadcast(docId, cursorSync, userId);
        } catch (Exception e) {
            log.error("Failed to serialize cursor sync", e);
        }
    }

    public void updateContent(String docId, String content) {
        documentContent.put(docId, content);
    }

    public void updateVersion(String docId, int version) {
        documentVersion.put(docId, version);
    }

    private String applyOperations(String source, List<EditOperation> ops) {
        StringBuilder sb = new StringBuilder(source != null ? source : "");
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

    private record HistoryEntry(int version, List<EditOperation> ops, String userId) {}
}
