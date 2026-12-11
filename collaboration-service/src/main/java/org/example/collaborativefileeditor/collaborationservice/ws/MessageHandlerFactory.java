package org.example.collaborativefileeditor.collaborationservice.ws;

import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class MessageHandlerFactory {

    private final Map<String, MessageHandler> handlers;

    public MessageHandlerFactory(EditMessageHandler edit,
                                 CursorMessageHandler cursor,
                                 PingMessageHandler ping) {
        this.handlers = Map.of(
                "EDIT", edit,
                "CURSOR", cursor,
                "PING", ping
        );
    }

    public MessageHandler getHandler(String type) {
        return handlers.get(type);
    }
}