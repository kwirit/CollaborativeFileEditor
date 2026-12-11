package org.example.collaborativefileeditor.collaborationservice.ot;

import org.example.collaborativefileeditor.common.dto.EditOperation;
import org.example.collaborativefileeditor.common.dto.OperationType;

import java.util.ArrayList;
import java.util.List;

public class OperationalTransform {

    public static List<EditOperation> transform(List<EditOperation> ops, List<EditOperation> againstOps) {
        List<EditOperation> result = new ArrayList<>(ops);
        for (EditOperation against : againstOps) {
            List<EditOperation> transformed = new ArrayList<>();
            for (EditOperation op : result) {
                EditOperation t = transform(op, against);
                if (t != null) {
                    transformed.add(t);
                }
            }
            result = transformed;
        }
        return result;
    }

    public static EditOperation transform(EditOperation op, EditOperation against) {
        return switch (op.type()) {
            case INSERT -> transformInsert(op.position(), op.text(), against);
            case DELETE -> transformDelete(op.position(), op.length(), against);
        };
    }

    private static EditOperation transformInsert(int i, String text, EditOperation against) {
        return switch (against.type()) {
            case INSERT -> {
                int j = against.position();
                int textLength = against.text().length();
                if (i < j) yield new EditOperation(OperationType.INSERT, i, text, 0);
                else yield new EditOperation(OperationType.INSERT, i + textLength, text, 0);
            }
            case DELETE -> {
                int j = against.position();
                int deleteLength = against.length();
                if (i <= j) yield new EditOperation(OperationType.INSERT, i, text, 0);
                else yield new EditOperation(OperationType.INSERT, Math.max(j, i - deleteLength), text, 0);
            }
        };
    }

    private static EditOperation transformDelete(int i, int l, EditOperation against) {
        return switch (against.type()) {
            case INSERT -> {
                int j = against.position();
                int tl = against.text().length();
                if (j < i) yield new EditOperation(OperationType.DELETE, i + tl, null, l);
                else yield new EditOperation(OperationType.DELETE, i, null, l);
            }
            case DELETE -> {
                int j = against.position();
                int ll = against.length();
                if (i + l <= j) yield new EditOperation(OperationType.DELETE, i, null, l);
                else if (i >= j + ll) yield new EditOperation(OperationType.DELETE, i - ll, null, l);
                else {
                    int beforeLen = Math.max(0, j - i);
                    int afterLen = Math.max(0, (i + l) - (j + ll));
                    int newPos = beforeLen > 0 ? i : j;
                    int newLen = beforeLen + afterLen;
                    if (newLen <= 0) yield null;
                    yield new EditOperation(OperationType.DELETE, newPos, null, newLen);
                }
            }
        };
    }
}
