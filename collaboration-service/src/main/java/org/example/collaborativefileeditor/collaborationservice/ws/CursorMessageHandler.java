package org.example.collaborativefileeditor.collaborationservice.ws;

import org.example.collaborativefileeditor.collaborationservice.service.CollaborationService;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
public class CursorMessageHandler implements MessageHandler {

    private final CollaborationService collaborationService;

    public CursorMessageHandler(CollaborationService collaborationService) {
        this.collaborationService = collaborationService;
    }

    @Override
    public Mono<Void> handle(MessageContext ctx) {
        collaborationService.handleCursor(ctx.docId(), ctx.userId(), ctx.message());
        return Mono.empty();
    }
}