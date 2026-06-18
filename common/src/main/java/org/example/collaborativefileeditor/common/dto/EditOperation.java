package org.example.collaborativefileeditor.common.dto;

public record EditOperation(
        OperationType type,
        int position,
        String text,
        int length
) {}
