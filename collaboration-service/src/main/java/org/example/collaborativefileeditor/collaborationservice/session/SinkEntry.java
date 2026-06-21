package org.example.collaborativefileeditor.collaborationservice.session;

import reactor.core.publisher.Sinks;

@FunctionalInterface
public interface SinkEntry {
    void tryEmitNext(String message);
}
