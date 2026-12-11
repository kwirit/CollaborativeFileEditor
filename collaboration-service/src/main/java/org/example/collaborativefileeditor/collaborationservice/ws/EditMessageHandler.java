package org.example.collaborativefileeditor.collaborationservice.ws;

import org.example.collaborativefileeditor.collaborationservice.service.CollaborationService;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
public class EditMessageHandler implements MessageHandler {

    private final CollaborationService collaborationService;

    public EditMessageHandler(CollaborationService collaborationService) {
        this.collaborationService = collaborationService;
    }

    @Override
    public Mono<Void> handle(MessageContext ctx) {
        return collaborationService.handleEdit(
                ctx.docId(), ctx.userId(), ctx.message(), ctx.jwt(), ctx.sink());
    }
}