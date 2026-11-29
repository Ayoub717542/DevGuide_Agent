package com.example.DevTutor.service;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrelloBoardSummaryTest {

    private static final String BOARDS_RESULT = "[{\"type\":\"text\",\"text\":\"{\\\"boards\\\":[{\\\"id\\\":\\\"b1\\\","
            + "\\\"name\\\":\\\"Java\\\",\\\"url\\\":\\\"https://trello.com/b/x/java\\\",\\\"closed\\\":false,"
            + "\\\"lists\\\":[{\\\"id\\\":\\\"l1\\\",\\\"name\\\":\\\"To Do\\\",\\\"pos\\\":1}]}],"
            + "\\\"pageInfo\\\":{\\\"hasNextPage\\\":false}}\"}]";

    @Test
    void keepsOnlyIdsNamesAndUrlsEvenInsideJsonText() {
        assertEquals(List.of(Map.of("id", "b1", "name", "Java", "url", "https://trello.com/b/x/java",
                        "lists", List.of(Map.of("id", "l1", "name", "To Do")))),
                TrelloMcpService.boards(TrelloMcpService.summary(BOARDS_RESULT)));
    }

    @Test
    void resultWithoutBoardsGivesNothing() {
        assertNull(TrelloMcpService.summary("Error: unknown action"));
        assertNull(TrelloMcpService.idsAndNames(Map.of("error", "bad")));
        assertTrue(TrelloMcpService.boards(TrelloMcpService.summary("{\"error\":\"bad\"}")).isEmpty());
    }
}
