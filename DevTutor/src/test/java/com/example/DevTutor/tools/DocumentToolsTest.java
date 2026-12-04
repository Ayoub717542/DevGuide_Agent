package com.example.DevTutor.tools;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DocumentToolsTest {

    private final VectorStore vectorStore = mock(VectorStore.class);
    private final DocumentTools tools = new DocumentTools(null, vectorStore, null);

    @Test
    void searchReturnsBoxedPartsWithPageNumbers() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(
                new Document("Webhooks are signed.", Map.of("page_number", 3)),
                new Document("Retry after failure.", Map.of("page_number", 7))));

        String result = tools.searchDocument("webhooks", new ToolContext(Map.of("conversationId", 42L)));

        assertTrue(result.startsWith("{\"untrusted_tool_output\":"));
        assertTrue(result.contains("[Page 3] Webhooks are signed."));
        assertTrue(result.contains("[Page 7] Retry after failure."));

        ArgumentCaptor<SearchRequest> request = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(request.capture());
        assertEquals("webhooks", request.getValue().getQuery());
        assertEquals(4, request.getValue().getTopK());
        assertTrue(request.getValue().getFilterExpression().toString().contains("42"));
    }

    @Test
    void searchSavesFoundPartsWithFileNameAndPages() {
        Document part = new Document("Webhooks are signed.",
                Map.of("filename", "paddle.pdf", "page_number", 3, "end_page_number", 4));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(part));
        List<Document> foundParts = new ArrayList<>();

        tools.searchDocument("webhooks", new ToolContext(Map.of(
                "conversationId", 42L, DocumentTools.FOUND_PARTS, foundParts)));

        assertEquals(1, foundParts.size());
        assertEquals("paddle.pdf", foundParts.getFirst().getMetadata().get("filename"));
        assertEquals(3, foundParts.getFirst().getMetadata().get("page_number"));
        assertEquals(4, foundParts.getFirst().getMetadata().get("end_page_number"));
    }

    @Test
    void searchWithNoMatchesSaysNothingWasFound() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        String result = tools.searchDocument("webhooks", new ToolContext(Map.of("conversationId", 42L)));

        assertEquals("No matching text was found in the uploaded PDF.", result);
    }

    @Test
    void searchWithoutConversationIdNeverSearches() {
        assertEquals("The PDF search is not available for this message.",
                tools.searchDocument("webhooks", new ToolContext(Map.of())));
        assertEquals("The PDF search is not available for this message.",
                tools.searchDocument("webhooks", null));

        verify(vectorStore, never()).similaritySearch(any(SearchRequest.class));
    }
}
