package org.example.collaborativefileeditor.collaborationservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.collaborativefileeditor.collaborationservice.ot.OperationalTransform;
import org.example.collaborativefileeditor.collaborationservice.session.SessionManager;
import org.example.collaborativefileeditor.collaborationservice.ws.CollaborationMessage;
import org.example.collaborativefileeditor.common.dto.EditOperation;
import org.example.collaborativefileeditor.common.dto.OperationType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CollaborationServiceTest {

    private static final String DOC_ID = "00000000-0000-0000-0000-000000000001";
    private static final String USER_ID = "00000000-0000-0000-0000-000000000002";

    private SessionManager sessionManager;
    private DocumentServiceClient documentClient;
    private ObjectMapper objectMapper;
    private Sinks.Many<String> sink;
    private CollaborationService service;

    @BeforeEach
    void setUp() throws Exception {
        sessionManager = mock(SessionManager.class);
        documentClient = mock(DocumentServiceClient.class);
        objectMapper = mock(ObjectMapper.class);
        sink = mock(Sinks.Many.class);
        service = new CollaborationService(sessionManager, documentClient, objectMapper);
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");
    }

    private static EditOperation insert(int position, String text) {
        return new EditOperation(OperationType.INSERT, position, text, 0);
    }

    private static CollaborationMessage message(int version, List<EditOperation> ops) {
        return new CollaborationMessage("EDIT", version, ops, null, null, USER_ID);
    }

    @Test
    void handleEdit_emptyOps_returnsEmptyWithoutSaving() {
        when(documentClient.getCurrentVersion(any(), any())).thenReturn(Mono.just(1));

        service.handleEdit(DOC_ID, USER_ID, message(1, List.of()), "jwt", sink).block();

        verify(documentClient, never()).saveVersion(any(), any(), any(), any());
        verify(documentClient, never()).getContent(any(), any());
    }

    @Test
    void handleEdit_nullOps_returnsEmptyWithoutSaving() {
        when(documentClient.getCurrentVersion(any(), any())).thenReturn(Mono.just(1));

        service.handleEdit(DOC_ID, USER_ID, message(1, null), "jwt", sink).block();

        verify(documentClient, never()).saveVersion(any(), any(), any(), any());
    }

    @Test
    void handleEdit_cachedContent_upsertsAndSaves() {
        service.updateContent(DOC_ID, "Hello");
        service.updateVersion(DOC_ID, 3);
        when(documentClient.getCurrentVersion(any(), any())).thenReturn(Mono.just(3));
        when(documentClient.saveVersion(any(), any(), any(), any())).thenReturn(Mono.empty());

        service.handleEdit(DOC_ID, USER_ID, message(3, List.of(insert(5, "World"))), "jwt", sink).block();

        ArgumentCaptor<String> contentCaptor = ArgumentCaptor.forClass(String.class);
        verify(documentClient).saveVersion(eq(UUID.fromString(DOC_ID)), contentCaptor.capture(),
                eq(UUID.fromString(USER_ID)), eq("jwt"));
        assertEquals("HelloWorld", contentCaptor.getValue());
    }

    @Test
    void handleEdit_noCachedContent_fetchesContentAndSaves() {
        service.updateVersion(DOC_ID, 1);
        when(documentClient.getCurrentVersion(any(), any())).thenReturn(Mono.just(1));
        when(documentClient.getContent(any(), any())).thenReturn(Mono.just("Base"));
        when(documentClient.saveVersion(any(), any(), any(), any())).thenReturn(Mono.empty());

        service.handleEdit(DOC_ID, USER_ID, message(1, List.of(insert(0, "Hi"))), "jwt", sink).block();

        verify(documentClient).getContent(any(), any());
        ArgumentCaptor<String> contentCaptor = ArgumentCaptor.forClass(String.class);
        verify(documentClient).saveVersion(any(), contentCaptor.capture(), any(), any());
        assertEquals("HiBase", contentCaptor.getValue());
    }

    @Test
    void handleEdit_staleClient_noHistory_appliesInitialOps() {
        service.updateContent(DOC_ID, "abc");
        service.updateVersion(DOC_ID, 5);
        when(documentClient.getCurrentVersion(any(), any())).thenReturn(Mono.just(5));
        when(documentClient.saveVersion(any(), any(), any(), any())).thenReturn(Mono.empty());

        service.handleEdit(DOC_ID, USER_ID, message(2, List.of(insert(3, "X"))), "jwt", sink).block();

        ArgumentCaptor<String> contentCaptor = ArgumentCaptor.forClass(String.class);
        verify(documentClient).saveVersion(any(), contentCaptor.capture(), any(), any());
        assertEquals("abcX", contentCaptor.getValue());
    }

    @Test
    void handleEdit_staleClient_withHistory_usesTransformedOps() {
        when(documentClient.getCurrentVersion(any(), any())).thenReturn(Mono.just(1), Mono.just(2));
        when(documentClient.saveVersion(any(), any(), any(), any())).thenReturn(Mono.empty());
        service.updateContent(DOC_ID, "a");
        service.updateVersion(DOC_ID, 1);

        service.handleEdit(DOC_ID, USER_ID, message(1, List.of(insert(1, "b"))), "jwt", sink).block();

        service.updateContent(DOC_ID, "ab");
        CollaborationMessage stale = message(1, List.of(insert(0, "Z")));
        List<EditOperation> transformed = List.of(insert(0, "T"));
        try (MockedStatic<OperationalTransform> ot = mockStatic(OperationalTransform.class)) {
            ot.when(() -> OperationalTransform.transform((List<EditOperation>) any(), (List<EditOperation>) any())).thenReturn(transformed);
            service.handleEdit(DOC_ID, USER_ID, stale, "jwt", sink).block();
        }

        ArgumentCaptor<String> contentCaptor = ArgumentCaptor.forClass(String.class);
        verify(documentClient, times(2)).saveVersion(any(), contentCaptor.capture(), any(), any());
        assertEquals(List.of("ab", "Tab"), contentCaptor.getAllValues());
    }

    @Test
    void handleEdit_versionError_fallsBackToCachedVersion() {
        service.updateContent(DOC_ID, "x");
        when(documentClient.getCurrentVersion(any(), any())).thenReturn(Mono.error(new RuntimeException("boom")));
        when(documentClient.saveVersion(any(), any(), any(), any())).thenReturn(Mono.empty());

        service.handleEdit(DOC_ID, USER_ID, message(0, List.of(insert(1, "y"))), "jwt", sink).block();

        ArgumentCaptor<String> contentCaptor = ArgumentCaptor.forClass(String.class);
        verify(documentClient).saveVersion(any(), contentCaptor.capture(), any(), any());
        assertEquals("xy", contentCaptor.getValue());
    }

    @Test
    void handleEdit_saveError_propagatesError() {
        service.updateContent(DOC_ID, "a");
        service.updateVersion(DOC_ID, 1);
        when(documentClient.getCurrentVersion(any(), any())).thenReturn(Mono.just(1));
        when(documentClient.saveVersion(any(), any(), any(), any()))
                .thenReturn(Mono.error(new RuntimeException("save failed")));

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> service.handleEdit(DOC_ID, USER_ID, message(1, List.of(insert(1, "b"))), "jwt", sink).block());

        assertEquals("save failed", ex.getMessage());
    }

    @Test
    void handleEdit_emptyCachedContent_upsertsFromEmpty() {
        service.updateContent(DOC_ID, "");
        service.updateVersion(DOC_ID, 1);
        when(documentClient.getCurrentVersion(any(), any())).thenReturn(Mono.just(1));
        when(documentClient.saveVersion(any(), any(), any(), any())).thenReturn(Mono.empty());

        service.handleEdit(DOC_ID, USER_ID, message(1, List.of(insert(0, "A"))), "jwt", sink).block();

        ArgumentCaptor<String> contentCaptor = ArgumentCaptor.forClass(String.class);
        verify(documentClient).saveVersion(any(), contentCaptor.capture(), any(), any());
        assertEquals("A", contentCaptor.getValue());
    }
}