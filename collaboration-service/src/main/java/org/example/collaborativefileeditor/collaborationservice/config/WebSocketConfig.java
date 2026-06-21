package org.example.collaborativefileeditor.collaborationservice.config;

import org.example.collaborativefileeditor.collaborationservice.ws.DocumentWebSocketHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.HandlerMapping;
import org.springframework.web.reactive.handler.SimpleUrlHandlerMapping;
import org.springframework.web.reactive.socket.WebSocketHandler;

import java.util.Map;

@Configuration
public class WebSocketConfig {

    @Bean
    public HandlerMapping webSocketMapping(DocumentWebSocketHandler handler) {
        return new SimpleUrlHandlerMapping(
                Map.of("/ws/document/**", (WebSocketHandler) handler),
                10
        );
    }
}
