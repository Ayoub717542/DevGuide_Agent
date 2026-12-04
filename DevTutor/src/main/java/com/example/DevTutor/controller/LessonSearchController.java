package com.example.DevTutor.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/lessons")
@RequiredArgsConstructor
public class LessonSearchController {

    private final VectorStore vectorStore;

    public record SearchResult(Double score, String text) {
    }

    @GetMapping("/search")
    @PreAuthorize("hasRole('ADMIN')")
    public List<SearchResult> search(@RequestParam String question,
                                     @RequestParam(required = false) Long conversationId) {
        SearchRequest.Builder request = SearchRequest.builder().query(question);
        if (conversationId != null) {
            request.filterExpression("conversationId == '" + conversationId + "'");
        }

        List<Document> results = vectorStore.similaritySearch(request.build());

        return results.stream()
                .map(document -> new SearchResult(document.getScore(), document.getText()))
                .toList();
    }
}
