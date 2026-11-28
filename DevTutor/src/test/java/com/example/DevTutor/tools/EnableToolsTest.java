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
        groups.put("trello_write", "## Trello rules");
        groups.put("image", "");
        return groups;
    }

    private static Map<?, ?> result(ToolCallback tool, String group) {
        return JSON.fromJson(tool.call("{\"group\":\"" + group + "\"}"), Map.class);
    }

    @Test
    void enablingAGroupReturnsItsNameAndRules() {
        ToolCallback tool = EnableTools.create(AVAILABLE);

        assertEquals(Map.of("enabled", "trello_write", "instructions", "## Trello rules"), result(tool, "trello_write"));
        assertEquals(Map.of("enabled", "image", "instructions", ""), result(tool, "image"));
    }

    @Test
    void unknownOrAttachedGroupsAreRefused() {
        ToolCallback tool = EnableTools.create(AVAILABLE);

        Map<?, ?> unknown = result(tool, "email");
        Map<?, ?> attached = result(tool, "github");

        assertEquals(false, unknown.get("success"));
        assertFalse(unknown.containsKey("enabled"));
        assertEquals(false, attached.get("success"));
        assertTrue(attached.get("error").toString().contains("trello_write"));
    }

    @Test
    void descriptionListsOnlyGroupsThatAreNotAttached() {
        String description = EnableTools.create(AVAILABLE).getToolDefinition().description();

        assertTrue(description.contains("- trello_write: "));
        assertTrue(description.contains("- image: "));
        assertFalse(description.contains("github"));
        assertFalse(description.contains("documents"));
    }

    @Test
    void resultIsUnderstoodByToolGroupAdvisor() {
        String output = EnableTools.create(AVAILABLE).call("{\"group\":\"trello_write\"}");

        assertEquals(Set.of("trello_write"), ToolGroupAdvisor.enabledGroups(List.of(
                new UserMessage("zid lia carte"),
                ToolResponseMessage.builder()
                        .responses(List.of(new ToolResponseMessage.ToolResponse("1", "enableTools", output)))
                        .build())));
    }
}
