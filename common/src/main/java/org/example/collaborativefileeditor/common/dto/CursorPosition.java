package org.example.collaborativefileeditor.common.dto;

public record CursorPosition(
        String userId,
        int position,
        String color
) {}
