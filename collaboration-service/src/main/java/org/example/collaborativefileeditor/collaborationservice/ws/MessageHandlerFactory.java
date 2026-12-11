package org.example.collaborativefileeditor.collaborationservice.ws;

import org.example.collaborativefileeditor.collaborationservice.service.CollaborationService;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.Map;

@Component
public class MessageHandlerFactory {

    private final Map<String, MessageHandler> handlers;

    public MessageHandlerFactory(CollaborationService collaborationService,
                                 PingMessageHandler ping) {
        this.handlers = Map.of(
                "EDIT", ctx -> collaborationService.handleEdit(
                        ctx.docId(), ctx.userId(), ctx.message(), ctx.jwt(), ctx.sink()),
                "CURSOR", ctx -> {
                    collaborationService.handleCursor(ctx.docId(), ctx.userId(), ctx.message());
                    return Mono.empty();
                },
                "PING", ping
        );
    }

    public MessageHandler getHandler(String type) {
        return handlers.get(type);
    }
}