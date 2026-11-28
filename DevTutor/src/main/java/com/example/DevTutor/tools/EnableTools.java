package com.example.DevTutor.tools;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.ai.util.JsonHelper;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

public final class EnableTools {

    private static final JsonHelper JSON = new JsonHelper();

    public static final Map<String, String> GROUPS = groups();

    public record Request(@ToolParam(description = "One group name from the list") String group) {
    }

    private EnableTools() {
    }

    private static Map<String, String> groups() {
        Map<String, String> groups = new LinkedHashMap<>();
        groups.put("github", "read GitHub repositories, issues, pull requests, commits and files");
        groups.put("trello_read", "read the student's Trello boards, lists, cards, checklists, Inbox and Planner");
        groups.put("trello_write", "create, change, move or archive Trello boards, lists, cards and checklists");
        groups.put("documents", "create a PDF or Word document for the student to download");
        groups.put("image", "draw or generate a picture");
        return Collections.unmodifiableMap(groups);
    }

    public static ToolCallback create(Map<String, String> instructionsByGroup) {
        String list = GROUPS.entrySet().stream()
                .filter(group -> instructionsByGroup.containsKey(group.getKey()))
                .map(group -> "- " + group.getKey() + ": " + group.getValue())
                .collect(Collectors.joining("\n"));
        return FunctionToolCallback.builder(ToolGroupAdvisor.ENABLE_TOOLS,
                        (Request request) -> enable(request, instructionsByGroup))
                .description("""
                        Turn on a group of tools that is not attached yet, then use those tools in your next step.
                        Call it only when the student needs one of these groups, in any language:
                        """ + list)
                .inputType(Request.class)
                .build();
    }

    static String enable(Request request, Map<String, String> instructionsByGroup) {
        String group = request == null ? null : request.group();
        if (group == null || !instructionsByGroup.containsKey(group)) {
            return JSON.toJson(Map.of(
                    "success", false,
                    "error", "Unknown or already attached group. Use one of: "
                            + String.join(", ", instructionsByGroup.keySet())));
        }
        return JSON.toJson(Map.of(
                "enabled", group,
                "instructions", instructionsByGroup.get(group)));
    }
}
