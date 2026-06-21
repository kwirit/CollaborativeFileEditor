package org.example.collaborativefileeditor.collaborationservice.ws;

import org.example.collaborativefileeditor.common.dto.CursorPosition;
import org.example.collaborativefileeditor.common.dto.EditOperation;

import java.util.List;

public record CollaborationMessage(
        String type,
        Integer version,
        List<EditOperation> ops,
        Integer position,
        List<CursorPosition> cursors,
        String byUser,
        String content
) {

    public CollaborationMessage(String type, Integer version, List<EditOperation> ops,
                                Integer position, List<CursorPosition> cursors, String byUser) {
        this(type, version, ops, position, cursors, byUser, null);
    }
}
