package org.example.collaborativefileeditor.collaborationservice.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.collaborativefileeditor.collaborationservice.service.CollaborationService;
import org.example.collaborativefileeditor.collaborationservice.service.DocumentServiceClient;
import org.example.collaborativefileeditor.collaborationservice.session.SessionManager;
import org.example.collaborativefileeditor.common.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.socket.HandshakeInfo;
import org.springframework.web.reactive.socket.WebSocketSession;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentWebSocketHandlerTest {

    @Mock
    private CollaborationService collaborationService;
    @Mock
    private DocumentServiceClient documentClient;
    @Mock
    private SessionManager sessionManager;
    @Mock
    private JwtUtil jwtUtil;

    private DocumentWebSocketHandler handler;

    @BeforeEach
    void setUp() {
        handler = new DocumentWebSocketHandler(
                collaborationService, documentClient, sessionManager, jwtUtil, new ObjectMapper());
    }

    private WebSocketSession sessionWithUri(String uri) {
        WebSocketSession session = mock(WebSocketSession.class);
        HandshakeInfo info = mock(HandshakeInfo.class);
        when(session.getHandshakeInfo()).thenReturn(info);
        when(info.getUri()).thenReturn(URI.create(uri));
        return session;
    }

    @Test
    void extractDocId_whenPathHasSegment_returnsLastSegment() {
        WebSocketSession session = sessionWithUri("/ws/doc42");

        Object docId = ReflectionTestUtils.invokeMethod(handler, "extractDocId", session);

        assertEquals("doc42", docId);
    }

    @Test
    void extractDocId_whenRootPath_returnsNull() {
        WebSocketSession session = sessionWithUri("/");

        Object docId = ReflectionTestUtils.invokeMethod(handler, "extractDocId", session);

        assertNull(docId);
    }

    @Test
    void extractDocId_whenTrailingSlash_returnsLastSegment() {
        WebSocketSession session = sessionWithUri("/ws/");

        Object docId = ReflectionTestUtils.invokeMethod(handler, "extractDocId", session);

        assertEquals("ws", docId);
    }

    @Test
    void extractToken_whenQueryHasToken_returnsTokenValue() {
        WebSocketSession session = sessionWithUri("/ws/doc42?token=abc123");

        Object token = ReflectionTestUtils.invokeMethod(handler, "extractToken", session);

        assertEquals("abc123", token);
    }

    @Test
    void extractToken_whenQueryMissing_returnsNull() {
        WebSocketSession session = sessionWithUri("/ws/doc42");

        Object token = ReflectionTestUtils.invokeMethod(handler, "extractToken", session);

        assertNull(token);
    }

    @Test
    void extractToken_whenQueryNotToken_returnsNull() {
        WebSocketSession session = sessionWithUri("/ws/doc42?foo=1");

        Object token = ReflectionTestUtils.invokeMethod(handler, "extractToken", session);

        assertNull(token);
    }

    @Test
    void handle_whenTokenMissing_closesSession() {
        WebSocketSession session = sessionWithUri("/ws/doc42");
        Mono<Void> closeMono = Mono.empty();
        when(session.close()).thenReturn(closeMono);

        Mono<Void> result = handler.handle(session);

        assertSame(closeMono, result);
    }

    @Test
    void handle_whenInvalidToken_closesSession() {
        WebSocketSession session = sessionWithUri("/ws/doc42?token=bad");
        when(jwtUtil.validateToken("bad")).thenReturn(Mono.error(new RuntimeException("bad token")));
        when(session.close()).thenReturn(Mono.empty());

        handler.handle(session).block();

        verify(session).close();
    }

    @Test
    void handle_whenValidToken_publishesStateAndStartsStreams() {
        String docId = "00000000-0000-0000-0000-000000000001";
        String token = "valid-token";
        UUID userId = UUID.randomUUID();
        WebSocketSession session = sessionWithUri("/ws/" + docId + "?token=" + token);

        when(jwtUtil.validateToken(token)).thenReturn(Mono.just(userId));
        when(documentClient.getContent(UUID.fromString(docId), token)).thenReturn(Mono.just("hello"));
        when(documentClient.getCurrentVersion(UUID.fromString(docId), token)).thenReturn(Mono.just(7));
        when(session.receive()).thenReturn(Flux.empty());
        when(session.send(any())).thenReturn(Mono.empty());

        handler.handle(session).block();

        verify(sessionManager).register(eq(docId), eq(userId.toString()), any());
        verify(collaborationService).updateContent(docId, "hello");
        verify(collaborationService).updateVersion(docId, 7);
        verify(session).send(any());
    }
}