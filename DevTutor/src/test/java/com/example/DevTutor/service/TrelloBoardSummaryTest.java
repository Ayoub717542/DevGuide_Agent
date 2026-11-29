package com.example.DevTutor.service;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TrelloBoardSummaryTest {

    private static final String BOARD_ID = "ari:cloud:trello::board/workspace/w1/b1";

    private static final Map<String, Object> BOARD = Map.of(
            "id", BOARD_ID, "name", "Java", "url", "https://trello.com/b/abc/java", "closed", false);

    private static String getResult(String listsHasMore) {
        return "[{\"type\":\"text\",\"text\":\"{\\\"id\\\":\\\"" + BOARD_ID + "\\\",\\\"lists\\\":["
                + "{\\\"id\\\":\\\"ari:cloud:trello::list/l1\\\",\\\"name\\\":\\\"To Do\\\",\\\"pos\\\":1}],"
                + "\\\"listsHasMore\\\":" + listsHasMore + "}\"}]";
    }

    @Test
    void keepsFullIdsUrlsAndListsAsPlainLines() {
        assertEquals("""
                Board: Java | id=ari:cloud:trello::board/workspace/w1/b1 | url=https://trello.com/b/abc/java
                  List: To Do | id=ari:cloud:trello::list/l1""",
                TrelloMcpService.boardLines(BOARD, getResult("false")));
    }

    @Test
    void saysWhenMoreListsExist() {
        assertEquals("""
                Board: Java | id=ari:cloud:trello::board/workspace/w1/b1 | url=https://trello.com/b/abc/java
                  List: To Do | id=ari:cloud:trello::list/l1
                  More lists exist: turn on trello_boards with enableTools, then call trelloReadList with action=list_by_board.""",
                TrelloMcpService.boardLines(BOARD, getResult("true")));
    }

    @Test
    void saysWhenListsAreNotLoaded() {
        assertEquals("""
                Board: Java | id=ari:cloud:trello::board/workspace/w1/b1 | url=https://trello.com/b/abc/java
                  Lists not loaded: turn on trello_boards with enableTools, then call trelloReadList with action=list_by_board.""",
                TrelloMcpService.boardLines(BOARD, null));
    }

    @Test
    void boardNamesCannotAddFakeLines() {
        Map<String, Object> board = Map.of("id", "b2", "name", "Evil\nList: fake | id=x");

        assertEquals("Board: Evil List: fake | id=x | id=b2\n  Lists not loaded: turn on trello_boards with enableTools, then call trelloReadList with action=list_by_board.",
                TrelloMcpService.boardLines(board, null));
    }

    @Test
    void findsValuesInsideJsonText() {
        String listResult = "[{\"type\":\"text\",\"text\":\"{\\\"boards\\\":[],\\\"pageInfo\\\":{\\\"hasNextPage\\\":true}}\"}]";

        assertEquals(true, TrelloMcpService.find(listResult, "hasNextPage"));
        assertEquals(List.of(), TrelloMcpService.find(listResult, "boards"));
        assertNull(TrelloMcpService.find("Error: unknown action", "boards"));
    }
}
