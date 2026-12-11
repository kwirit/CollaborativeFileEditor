package org.example.collaborativefileeditor.collaborationservice.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
public class PingMessageHandler implements MessageHandler {

    private static final Logger log = LoggerFactory.getLogger(PingMessageHandler.class);

    private final ObjectMapper objectMapper;

    public PingMessageHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> handle(MessageContext ctx) {
        try {
            String pong = objectMapper.writeValueAsString(
                    new CollaborationMessage("PONG", null, null, null, null, null));
            ctx.sink().tryEmitNext(pong);
        } catch (Exception e) {
            log.error("Failed to serialize PONG", e);
        }
        return Mono.empty();
    }
}