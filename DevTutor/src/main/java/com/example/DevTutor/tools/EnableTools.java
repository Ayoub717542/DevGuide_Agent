package com.example.DevTutor.tools;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.ai.util.JsonHelper;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public final class EnableTools {

    private static final JsonHelper JSON = new JsonHelper();

    public static final Map<String, Set<String>> TRELLO_TOOLS = trelloTools();

    public static final Map<String, String> GROUPS = groups();

    public record Request(@ToolParam(description = "One group name from the list") String group) {
    }

    private EnableTools() {
    }

    private static Map<String, Set<String>> trelloTools() {
        Map<String, Set<String>> groups = new LinkedHashMap<>();
        groups.put("trello_boards", Set.of("trelloReadBoard", "trelloReadList", "trelloReadWorkspace"));
        groups.put("trello_cards", Set.of("trelloReadCard", "trelloSearch"));
        groups.put("trello_card_changes", Set.of("trelloWriteCard", "trelloReadMember"));
        groups.put("trello_board_changes", Set.of("trelloWriteBoard", "trelloWriteList"));
        groups.put("trello_checklists", Set.of("trelloReadChecklist", "trelloWriteChecklist"));
        groups.put("trello_inbox", Set.of("trelloReadInbox", "trelloWriteInbox"));
        groups.put("trello_planner", Set.of("trelloReadPlanner", "trelloWritePlanner", "trelloReadMember"));
        return Collections.unmodifiableMap(groups);
    }

    private static Map<String, String> groups() {
        Map<String, String> groups = new LinkedHashMap<>();
        groups.put("github", "read GitHub repositories, issues, pull requests, commits and files");
        groups.put("trello_boards", "see the student's Trello boards, lists and workspaces");
        groups.put("trello_cards", "read or search Trello cards");
        groups.put("trello_card_changes", "create, change, move or archive Trello cards"
                + " (find the list or card first with trello_boards or trello_cards)");
        groups.put("trello_board_changes", "create or change Trello boards and lists");
        groups.put("trello_checklists", "read or change checklists on Trello cards");
        groups.put("trello_inbox", "read or add items in the Trello Inbox");
        groups.put("trello_planner", "read or change Trello Planner events and focus time");
        groups.put("documents", "create a PDF or Word document for the student to download");
        groups.put("image", "draw or generate a picture");
        return Collections.unmodifiableMap(groups);
    }

    public static ToolCallback create(Map<String, String> instructionsByGroup) {
        String list = GROUPS.entrySet().stream()
                .filter(group -> instructionsByGroup.containsKey(group.getKey()))
                .map(group -> "- " + group.getKey() + ": " + group.getValue())
                .collect(Collectors.joining("\n"));
        Set<String> sentInstructions = ConcurrentHashMap.newKeySet();
        return FunctionToolCallback.builder(ToolGroupAdvisor.ENABLE_TOOLS,
                        (Request request) -> enable(request, instructionsByGroup, sentInstructions))
                .description("""
                        Turn on a group of tools that is not attached yet, then use those tools in your next step.
                        Call it only when the student needs one of these groups, in any language.
                        You may turn on more than one group:
                        """ + list)
                .inputType(Request.class)
                .build();
    }

    static String enable(Request request, Map<String, String> instructionsByGroup, Set<String> sentInstructions) {
        String group = request == null ? null : request.group();
        if (group == null || !instructionsByGroup.containsKey(group)) {
            return JSON.toJson(Map.of(
                    "success", false,
                    "error", "Unknown or already attached group. Use one of: "
                            + String.join(", ", instructionsByGroup.keySet())));
        }
        String instructions = instructionsByGroup.get(group);
        return JSON.toJson(Map.of(
                "enabled", group,
                "instructions", sentInstructions.add(instructions) ? instructions : ""));
    }
}
