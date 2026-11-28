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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnableToolsTest {

    private static final JsonHelper JSON = new JsonHelper();

    private static final Map<String, String> AVAILABLE = available();

    private static Map<String, String> available() {
        Map<String, String> groups = new LinkedHashMap<>();
        groups.put("trello_card_changes", "## Trello rules");
        groups.put("trello_cards", "## Trello rules");
        groups.put("image", "");
        return groups;
    }

    private static Map<?, ?> result(ToolCallback tool, String group) {
        return JSON.fromJson(tool.call("{\"group\":\"" + group + "\"}"), Map.class);
    }

    @Test
    void enablingAGroupReturnsItsNameAndRules() {
        ToolCallback tool = EnableTools.create(AVAILABLE);

        assertEquals(Map.of("enabled", "trello_card_changes", "instructions", "## Trello rules"), result(tool, "trello_card_changes"));
        assertEquals(Map.of("enabled", "image", "instructions", ""), result(tool, "image"));
    }

    @Test
    void sameRulesAreSentOnlyOnce() {
        ToolCallback tool = EnableTools.create(AVAILABLE);

        assertEquals("## Trello rules", result(tool, "trello_card_changes").get("instructions"));
        assertEquals("", result(tool, "trello_cards").get("instructions"));
    }

    @Test
    void everyTrelloGroupIsDescribed() {
        assertTrue(EnableTools.GROUPS.keySet().containsAll(EnableTools.TRELLO_TOOLS.keySet()));
    }

    @Test
    void unknownOrAttachedGroupsAreRefused() {
        ToolCallback tool = EnableTools.create(AVAILABLE);

        Map<?, ?> unknown = result(tool, "email");
        Map<?, ?> attached = result(tool, "github");

        assertEquals(false, unknown.get("success"));
        assertFalse(unknown.containsKey("enabled"));
        assertEquals(false, attached.get("success"));
        assertTrue(attached.get("error").toString().contains("trello_card_changes"));
    }

    @Test
    void descriptionListsOnlyGroupsThatAreNotAttached() {
        String description = EnableTools.create(AVAILABLE).getToolDefinition().description();

        assertTrue(description.contains("- trello_card_changes: "));
        assertTrue(description.contains("- image: "));
        assertFalse(description.contains("github"));
        assertFalse(description.contains("documents"));
    }

    @Test
    void resultIsUnderstoodByToolGroupAdvisor() {
        String output = EnableTools.create(AVAILABLE).call("{\"group\":\"trello_card_changes\"}");

        assertEquals(Set.of("trello_card_changes"), ToolGroupAdvisor.enabledGroups(List.of(
                new UserMessage("zid lia carte"),
                ToolResponseMessage.builder()
                        .responses(List.of(new ToolResponseMessage.ToolResponse("1", "enableTools", output)))
                        .build())));
    }
}
