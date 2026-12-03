package com.example.DevTutor.tools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.ai.util.JsonHelper;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public final class EnableTools {

    private static final JsonHelper JSON = new JsonHelper();

    private static final Logger log = LoggerFactory.getLogger(EnableTools.class);

    public static final Map<String, Set<String>> TRELLO_TOOLS = trelloTools();

    public static final Map<String, String> GROUPS = groups();

    public record Request(@ToolParam(description = "Every group name you need from the list") List<String> groups) {
    }

    private EnableTools() {
    }

    private static Map<String, Set<String>> trelloTools() {
        Map<String, Set<String>> groups = new LinkedHashMap<>();
        groups.put("trello_summary", Set.of());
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
        groups.put("trello_summary", "see the student's Trello boards, lists and links (no tools; use this first)");
        groups.put("trello_boards", "read board details the summary does not have: more than 25 lists,"
                + " boards after the first 10, archived boards, labels, activity, workspace boards");
        groups.put("trello_cards", "read or search Trello cards");
        groups.put("trello_card_changes", "create, change, move or archive Trello cards");
        groups.put("trello_board_changes", "create or change Trello boards and lists");
        groups.put("trello_checklists", "read or change checklists on Trello cards");
        groups.put("trello_inbox", "read or add items in the Trello Inbox");
        groups.put("trello_planner", "read or change Trello Planner events and focus time");
        groups.put("documents", "create a PDF or Word document for the student to download");
        groups.put("image", "draw or generate a picture");
        groups.put("pdf_pages", "read whole pages of the uploaded PDF by page number, or rewrite it into a new PDF");
        return Collections.unmodifiableMap(groups);
    }

    public static ToolCallback create(Map<String, Supplier<String>> instructionsByGroup) {
        String list = GROUPS.entrySet().stream()
                .filter(group -> instructionsByGroup.containsKey(group.getKey()))
                .map(group -> "- " + group.getKey() + ": " + group.getValue())
                .collect(Collectors.joining("\n"));
        Set<Supplier<String>> sentInstructions = ConcurrentHashMap.newKeySet();
        return FunctionToolCallback.builder(ToolGroupAdvisor.ENABLE_TOOLS,
                        (Request request) -> enable(request, instructionsByGroup, sentInstructions))
                .description("""
                        Turn on tool groups that are not attached yet, then use their tools.
                        Call it only when the student needs one of these groups, in any language.
                        Put every group the task needs in one call.
                        For Trello groups the result also lists the student's boards and lists with their ids,
                        so you do not need to read them again:
                        """ + list)
                .inputType(Request.class)
                .build();
    }

    static String enable(Request request, Map<String, Supplier<String>> instructionsByGroup,
                         Set<Supplier<String>> sentInstructions) {
        List<String> groups = request == null || request.groups() == null
                ? List.of()
                : request.groups().stream().distinct().toList();
        if (groups.isEmpty() || !instructionsByGroup.keySet().containsAll(groups)) {
            log.info("enableTools: groups={}, success=false", groups);
            return JSON.toJson(Map.of(
                    "success", false,
                    "error", "Unknown or already attached group. Use only: "
                            + String.join(", ", instructionsByGroup.keySet())));
        }
        String instructions = groups.stream()
                .map(instructionsByGroup::get)
                .filter(sentInstructions::add)
                .map(Supplier::get)
                .filter(text -> !text.isEmpty())
                .collect(Collectors.joining("\n"));
        log.info("enableTools: groups={}, success=true", groups);
        return JSON.toJson(Map.of("enabled", groups, "instructions", instructions));
    }
}
