package com.example.DevTutor.service;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import com.example.DevTutor.tools.ApprovalToolCallback;
import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.ai.util.JsonHelper;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class TrelloMcpService {

    private static final JsonHelper JSON = new JsonHelper();

    private static final int MAX_BOARDS_WITH_LISTS = 10;

    private final TrelloOAuthService trelloOAuthService;
    private final Map<String, SyncMcpToolCallbackProvider> userTools = new ConcurrentHashMap<>();
    private final Map<String, McpSyncClient> userClients = new ConcurrentHashMap<>();
    private final Map<String, PendingAction> pending = new ConcurrentHashMap<>();

    public record PendingAction(String id, @JsonIgnore String email, String toolName, String input,
                                @JsonIgnore ToolCallback tool) {
    }

    public List<PendingAction> pendingFor(String email) {
        return pending.values().stream().filter(action -> action.email().equals(email)).toList();
    }

    public String approve(String id, String email) {
        PendingAction action = take(id, email);
        return action.tool().call(action.input());
    }

    public void reject(String id, String email) {
        take(id, email);
    }

    private PendingAction take(String id, String email) {
        PendingAction action = pending.get(id);
        if (action == null || !action.email().equals(email) || !pending.remove(id, action)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Pending action not found");
        }
        return action;
    }

    public List<ToolCallback> toolsFor(String email) {
        if (trelloOAuthService.validAccessToken(email).isEmpty()) {
            forget(email);
            return List.of();
        }
        try {
            return Arrays.stream(userTools.computeIfAbsent(email, this::connect).getToolCallbacks())
                    .map(tool -> isRead(tool) ? tool : new ApprovalToolCallback(tool, email, pending))
                    .toList();
        } catch (RuntimeException e) {
            forget(email);
            return List.of();
        }
    }

    public String boardSummary(String email) {
        try {
            ToolCallback readBoard = toolsFor(email).stream()
                    .filter(tool -> tool.getToolDefinition().name().equals("trelloReadBoard"))
                    .findFirst()
                    .orElse(null);
            if (readBoard == null) {
                return "";
            }
            Object result = parse(readBoard.call("{\"action\":\"list\"}"));
            List<Map<?, ?>> boards = maps(find(result, "boards"));
            if (boards.isEmpty()) {
                return "";
            }
            List<String> lines = IntStream.range(0, boards.size()).parallel()
                    .mapToObj(i -> boardLines(boards.get(i),
                            i < MAX_BOARDS_WITH_LISTS ? fullBoard(readBoard, boards.get(i)) : null))
                    .toList();
            String summary = String.join("\n", lines);
            if (Boolean.TRUE.equals(find(result, "hasNextPage"))) {
                summary += "\nMore boards exist: turn on trello_boards with enableTools, then call trelloReadBoard with action=list and the next cursor.";
            }
            return summary;
        } catch (RuntimeException e) {
            log.warn("Could not read Trello boards: {}", e.getClass().getSimpleName());
            return "";
        }
    }

    private static Object fullBoard(ToolCallback readBoard, Map<?, ?> board) {
        try {
            if (board.get("id") instanceof String id) {
                return parse(readBoard.call(JSON.toJson(Map.of("action", "get", "boardId", id))));
            }
        } catch (RuntimeException e) {
            log.warn("Could not read lists of a Trello board: {}", e.getClass().getSimpleName());
        }
        return null;
    }

    static String boardLines(Map<?, ?> board, Object fullBoard) {
        StringBuilder lines = new StringBuilder("Board: ").append(oneLine(board.get("name")))
                .append(field("id", board.get("id")))
                .append(field("url", board.get("url")));
        Object lists = find(fullBoard, "lists");
        if (!(lists instanceof List<?>)) {
            return lines.append("\n  Lists not loaded: turn on trello_boards with enableTools, then call trelloReadList with action=list_by_board.").toString();
        }
        for (Map<?, ?> list : maps(lists)) {
            lines.append("\n  List: ").append(oneLine(list.get("name"))).append(field("id", list.get("id")));
        }
        if (Boolean.TRUE.equals(find(fullBoard, "listsHasMore"))) {
            lines.append("\n  More lists exist: turn on trello_boards with enableTools, then call trelloReadList with action=list_by_board.");
        }
        return lines.toString();
    }

    private static String field(String name, Object value) {
        return value == null ? "" : " | " + name + "=" + oneLine(value);
    }

    private static String oneLine(Object value) {
        return value == null ? "" : value.toString().replaceAll("[\r\n]+", " ");
    }

    static Object find(Object value, String key) {
        if (value instanceof String text && (text.startsWith("{") || text.startsWith("["))) {
            Object parsed = parse(text);
            return parsed instanceof String ? null : find(parsed, key);
        }
        if (value instanceof Map<?, ?> map) {
            if (map.containsKey(key)) {
                return map.get(key);
            }
            return map.values().stream().map(child -> find(child, key)).filter(Objects::nonNull)
                    .findFirst().orElse(null);
        }
        if (value instanceof List<?> list) {
            return list.stream().map(child -> find(child, key)).filter(Objects::nonNull)
                    .findFirst().orElse(null);
        }
        return null;
    }

    private static List<Map<?, ?>> maps(Object value) {
        if (!(value instanceof List<?> list)) {
            return List.of();
        }
        return list.stream().filter(Map.class::isInstance).<Map<?, ?>>map(Map.class::cast).toList();
    }

    private static Object parse(String text) {
        try {
            return JSON.fromJson(text, Object.class);
        } catch (RuntimeException e) {
            return text;
        }
    }

    public void forget(String email) {
        userTools.remove(email);
        McpSyncClient client = userClients.remove(email);
        if (client != null) {
            client.closeGracefully();
        }
    }

    private boolean isRead(ToolCallback tool) {
        String name = tool.getToolDefinition().name();
        return name.startsWith("trelloRead") || name.equals("trelloSearch");
    }

    private SyncMcpToolCallbackProvider connect(String email) {
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport
                .builder("https://mcp.trello.com")
                .endpoint("/v1")
                .httpRequestCustomizer((request, method, uri, body, context) ->
                        request.setHeader("Authorization", "Bearer "
                                + trelloOAuthService.validAccessToken(email).orElse("")))
                .build();

        McpSyncClient client = McpClient.sync(transport)
                .clientInfo(new McpSchema.Implementation("DevTutor", "1.0"))
                .requestTimeout(Duration.ofSeconds(60))
                .build();
        client.initialize();
        userClients.put(email, client);

        SyncMcpToolCallbackProvider provider = SyncMcpToolCallbackProvider.builder().mcpClients(client).build();
        logToolSizes(provider.getToolCallbacks());
        return provider;
    }

    private static void logToolSizes(ToolCallback[] tools) {
        try {
            Map<String, Integer> sizes = Arrays.stream(tools).collect(Collectors.toMap(
                    tool -> tool.getToolDefinition().name(),
                    tool -> tool.getToolDefinition().name().length()
                            + tool.getToolDefinition().description().length()
                            + tool.getToolDefinition().inputSchema().length(),
                    Integer::sum));
            String details = sizes.entrySet().stream()
                    .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                    .map(entry -> entry.getKey() + "=" + entry.getValue())
                    .collect(Collectors.joining(", "));
            log.info("Trello tools: count={}, total={} chars, {}",
                    sizes.size(), sizes.values().stream().mapToInt(Integer::intValue).sum(), details);
        } catch (RuntimeException e) {
            log.warn("Could not measure Trello tool sizes", e);
        }
    }
}
