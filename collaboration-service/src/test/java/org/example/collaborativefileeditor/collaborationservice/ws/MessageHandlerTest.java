package org.example.collaborativefileeditor.collaborationservice.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.collaborativefileeditor.collaborationservice.service.CollaborationService;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MessageHandlerTest {

    private final CollaborationService collaborationService = mock(CollaborationService.class);
    private final ObjectMapper objectMapper = new ObjectMapper();

    private final EditMessageHandler editHandler = new EditMessageHandler(collaborationService);
    private final CursorMessageHandler cursorHandler = new CursorMessageHandler(collaborationService);
    private final PingMessageHandler pingHandler = new PingMessageHandler(objectMapper);
    private final MessageHandlerFactory factory =
            new MessageHandlerFactory(editHandler, cursorHandler, pingHandler);

    @Test
    void getHandler_whenEdit_returnsEditHandler() {
        assertSame(editHandler, factory.getHandler("EDIT"));
    }

    @Test
    void getHandler_whenCursor_returnsCursorHandler() {
        assertSame(cursorHandler, factory.getHandler("CURSOR"));
    }

    @Test
    void getHandler_whenPing_returnsPingHandler() {
        assertSame(pingHandler, factory.getHandler("PING"));
    }

    @Test
    void getHandler_whenUnknownType_returnsNull() {
        assertNull(factory.getHandler("FOO"));
    }

    @Test
    void handle_whenEditMessage_delegatesToCollaborationService() throws Exception {
        MessageContext ctx = ctx("EDIT", "{\"type\":\"EDIT\",\"version\":1,\"ops\":[]}");
        when(collaborationService.handleEdit(any(), any(), any(), any(), any())).thenReturn(Mono.empty());

        Mono<Void> result = editHandler.handle(ctx);

        verify(collaborationService).handleEdit(
                ctx.docId(), ctx.userId(), ctx.message(), ctx.jwt(), ctx.sink());
        result.block();
    }

    @Test
    void handle_whenCursorMessage_callsHandleCursor() throws Exception {
        MessageContext ctx = ctx("CURSOR", "{\"type\":\"CURSOR\",\"position\":3}");

        Mono<Void> result = cursorHandler.handle(ctx);

        verify(collaborationService).handleCursor(ctx.docId(), ctx.userId(), ctx.message());
        result.block();
    }

    @Test
    void handle_whenPingMessage_emitsPong() throws Exception {
        Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();
        List<String> emitted = new ArrayList<>();
        sink.asFlux().subscribe(emitted::add);
        CollaborationMessage message =
                objectMapper.readValue("{\"type\":\"PING\"}", CollaborationMessage.class);
        MessageContext ctx = new MessageContext("doc1", "user1", message, "jwt", sink);

        Mono<Void> result = pingHandler.handle(ctx);
        result.block();

        assertEquals(1, emitted.size());
        assertTrue(emitted.get(0).contains("PONG"));
    }

    private MessageContext ctx(String type, String text) throws Exception {
        Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();
        CollaborationMessage message = objectMapper.readValue(text, CollaborationMessage.class);
        return new MessageContext("doc1", "user1", message, "jwt", sink);
    }
}