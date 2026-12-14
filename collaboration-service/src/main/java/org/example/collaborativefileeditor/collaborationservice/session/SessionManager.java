package org.example.collaborativefileeditor.collaborationservice.session;

import org.example.collaborativefileeditor.common.dto.CursorPosition;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import org.springframework.stereotype.Component;

@Component
public class SessionManager {

    private final Map<String, Map<String, Consumer<String>>> docSessions = new ConcurrentHashMap<>();
    private final Map<String, Map<String, CursorPosition>> docCursors = new ConcurrentHashMap<>();

    public void register(String docId, String userId, Consumer<String> sink) {
        docSessions.computeIfAbsent(docId, k -> new ConcurrentHashMap<>()).put(userId, sink);
    }

    public void unregister(String docId, String userId) {
        var sessions = docSessions.get(docId);
        if (sessions != null) {
            sessions.remove(userId);
            if (sessions.isEmpty()) {
                docSessions.remove(docId);
                docCursors.remove(docId);
            }
        }
    }

    public void broadcast(String docId, String message, String excludeUserId) {
        var sessions = docSessions.get(docId);
        if (sessions != null) {
            sessions.forEach((userId, sink) -> {
                if (!userId.equals(excludeUserId)) {
                    sink.accept(message);
                }
            });
        }
    }

    public void broadcastAll(String docId, String message) {
        broadcast(docId, message, null);
    }

    public void updateCursor(String docId, String userId, int position, String color) {
        docCursors.computeIfAbsent(docId, k -> new ConcurrentHashMap<>())
                .put(userId, new CursorPosition(userId, position, color));
    }

    public List<CursorPosition> getCursors(String docId) {
        var cursors = docCursors.get(docId);
        if (cursors == null) return List.of();
        return List.copyOf(cursors.values());
    }

    public boolean hasSessions(String docId) {
        var sessions = docSessions.get(docId);
        return sessions != null && !sessions.isEmpty();
    }
}
