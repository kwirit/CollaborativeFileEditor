package org.example.collaborativefileeditor.collaborationservice.ws;

import reactor.core.publisher.Mono;

public interface MessageHandler {

    Mono<Void> handle(MessageContext ctx);
}