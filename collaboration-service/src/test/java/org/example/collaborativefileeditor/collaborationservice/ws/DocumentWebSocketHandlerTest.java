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
import reactor.core.publisher.Sinks;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
        ObjectMapper objectMapper = new ObjectMapper();
        handler = new DocumentWebSocketHandler(
                collaborationService, documentClient, sessionManager, jwtUtil, objectMapper,
                new MessageHandlerFactory(
                        new EditMessageHandler(collaborationService),
                        new CursorMessageHandler(collaborationService),
                        new PingMessageHandler(objectMapper)));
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

    @Test
    void handleMessage_whenEditType_delegatesToHandleEdit() {
        WebSocketSession session = mock(WebSocketSession.class);
        Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();
        Mono<Void> editResult = Mono.empty();
        when(collaborationService.handleEdit(any(), any(), any(), any(), any())).thenReturn(editResult);
        String text = "{\"type\":\"EDIT\",\"version\":1,\"ops\":[]}";

        Object result = ReflectionTestUtils.invokeMethod(handler, "handleMessage",
                session, "doc1", "user1", text, "jwt", sink);

        verify(collaborationService).handleEdit(
                eq("doc1"), eq("user1"), any(CollaborationMessage.class), eq("jwt"), eq(sink));
        assertSame(editResult, result);
    }

    @Test
    void handleMessage_whenCursorType_delegatesToHandleCursor() {
        WebSocketSession session = mock(WebSocketSession.class);
        Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();
        String text = "{\"type\":\"CURSOR\",\"position\":5}";

        Mono<Void> result = (Mono<Void>) ReflectionTestUtils.invokeMethod(handler, "handleMessage",
                session, "doc1", "user1", text, "jwt", sink);

        verify(collaborationService).handleCursor(eq("doc1"), eq("user1"), any(CollaborationMessage.class));
        result.block();
    }

    @Test
    void handleMessage_whenPingType_emitsPong() {
        WebSocketSession session = mock(WebSocketSession.class);
        Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();
        List<String> emitted = new ArrayList<>();
        sink.asFlux().subscribe(emitted::add);
        String text = "{\"type\":\"PING\"}";

        Mono<Void> result = (Mono<Void>) ReflectionTestUtils.invokeMethod(handler, "handleMessage",
                session, "doc1", "user1", text, "jwt", sink);
        result.block();

        assertEquals(1, emitted.size());
        assertTrue(emitted.get(0).contains("PONG"));
    }

    @Test
    void handleMessage_whenUnknownType_returnsEmptyWithoutCallingService() {
        WebSocketSession session = mock(WebSocketSession.class);
        Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();
        String text = "{\"type\":\"FOO\"}";

        Mono<Void> result = (Mono<Void>) ReflectionTestUtils.invokeMethod(handler, "handleMessage",
                session, "doc1", "user1", text, "jwt", sink);

        verify(collaborationService, never()).handleEdit(any(), any(), any(), any(), any());
        verify(collaborationService, never()).handleCursor(any(), any(), any());
        result.block();
    }

    @Test
    void handleMessage_whenNullType_returnsEmptyWithoutCallingService() {
        WebSocketSession session = mock(WebSocketSession.class);
        Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();
        String text = "{\"type\":null}";

        Mono<Void> result = (Mono<Void>) ReflectionTestUtils.invokeMethod(handler, "handleMessage",
                session, "doc1", "user1", text, "jwt", sink);

        verify(collaborationService, never()).handleEdit(any(), any(), any(), any(), any());
        verify(collaborationService, never()).handleCursor(any(), any(), any());
        result.block();
    }

    @Test
    void handleMessage_whenInvalidJson_returnsEmptyWithoutCallingService() {
        WebSocketSession session = mock(WebSocketSession.class);
        Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();
        String text = "not-json";

        Mono<Void> result = (Mono<Void>) ReflectionTestUtils.invokeMethod(handler, "handleMessage",
                session, "doc1", "user1", text, "jwt", sink);

        verify(collaborationService, never()).handleEdit(any(), any(), any(), any(), any());
        verify(collaborationService, never()).handleCursor(any(), any(), any());
        result.block();
    }
}