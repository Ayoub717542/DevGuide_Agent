package com.example.DevTutor.tools;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.util.JsonHelper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnableToolsTest {

    private static final JsonHelper JSON = new JsonHelper();

    private final AtomicInteger trelloRulesLoads = new AtomicInteger();

    private final Map<String, Supplier<String>> available = available();

    private Map<String, Supplier<String>> available() {
        Supplier<String> trelloRules = () -> {
            trelloRulesLoads.incrementAndGet();
            return "## Trello rules and boards";
        };
        Map<String, Supplier<String>> groups = new LinkedHashMap<>();
        groups.put("trello_boards", trelloRules);
        groups.put("trello_card_changes", trelloRules);
        groups.put("image", () -> "");
        return groups;
    }

    private static Map<?, ?> result(ToolCallback tool, String groupsJson) {
        return JSON.fromJson(tool.call("{\"groups\":" + groupsJson + "}"), Map.class);
    }

    @Test
    void oneCallEnablesSeveralGroupsAndLoadsSharedRulesOnce() {
        ToolCallback tool = EnableTools.create(available);

        Map<?, ?> result = result(tool, "[\"trello_boards\",\"trello_card_changes\",\"image\"]");

        assertEquals(List.of("trello_boards", "trello_card_changes", "image"), result.get("enabled"));
        assertEquals("## Trello rules and boards", result.get("instructions"));
        assertEquals(1, trelloRulesLoads.get());
    }

    @Test
    void rulesAreNotSentAgainInALaterCall() {
        ToolCallback tool = EnableTools.create(available);

        result(tool, "[\"trello_boards\"]");

        assertEquals("", result(tool, "[\"trello_card_changes\"]").get("instructions"));
        assertEquals(1, trelloRulesLoads.get());
    }

    @Test
    void unknownOrAttachedGroupsAreRefused() {
        ToolCallback tool = EnableTools.create(available);

        Map<?, ?> unknown = result(tool, "[\"trello_boards\",\"github\"]");
        Map<?, ?> empty = result(tool, "[]");

        assertEquals(false, unknown.get("success"));
        assertFalse(unknown.containsKey("enabled"));
        assertTrue(unknown.get("error").toString().contains("trello_card_changes"));
        assertEquals(false, empty.get("success"));
        assertEquals(0, trelloRulesLoads.get());
    }

    @Test
    void descriptionListsOnlyGroupsThatAreNotAttached() {
        String description = EnableTools.create(available).getToolDefinition().description();

        assertTrue(description.contains("- trello_card_changes: "));
        assertTrue(description.contains("- image: "));
        assertFalse(description.contains("github"));
        assertFalse(description.contains("documents"));
    }

    @Test
    void trelloSummaryAttachesNoToolsAndBoardsKeepTheirTools() {
        assertEquals(Set.of(), EnableTools.TRELLO_TOOLS.get("trello_summary"));
        assertEquals(Set.of("trelloReadBoard", "trelloReadList", "trelloReadWorkspace"),
                EnableTools.TRELLO_TOOLS.get("trello_boards"));
        assertEquals(Set.of("trelloWriteCard", "trelloReadMember"), EnableTools.TRELLO_TOOLS.get("trello_card_changes"));
    }

    @Test
    void everyTrelloGroupIsDescribed() {
        assertTrue(EnableTools.GROUPS.keySet().containsAll(EnableTools.TRELLO_TOOLS.keySet()));
    }

    @Test
    void resultIsUnderstoodByToolGroupAdvisor() {
        String output = EnableTools.create(available).call("{\"groups\":[\"trello_boards\",\"image\"]}");

        assertEquals(Set.of("trello_boards", "image"), ToolGroupAdvisor.enabledGroups(List.of(
                new UserMessage("zid lia carte"),
                ToolResponseMessage.builder()
                        .responses(List.of(new ToolResponseMessage.ToolResponse("1", "enableTools", output)))
                        .build())));
    }
}
