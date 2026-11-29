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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class TrelloMcpService {

    private static final JsonHelper JSON = new JsonHelper();

    private static final Set<String> KEPT_FIELDS = Set.of("id", "name", "url");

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
            List<?> boards = boards(summary(readBoard.call("{\"action\":\"list\"}")));
            if (boards.isEmpty()) {
                return "";
            }
            List<Object> withLists = boards.stream().limit(MAX_BOARDS_WITH_LISTS).parallel()
                    .map(board -> withLists(readBoard, board))
                    .toList();
            return JSON.toJson(withLists);
        } catch (RuntimeException e) {
            log.warn("Could not read Trello boards: {}", e.getClass().getSimpleName());
            return "";
        }
    }

    private static Object withLists(ToolCallback readBoard, Object board) {
        try {
            if (board instanceof Map<?, ?> map && map.get("id") instanceof String id) {
                Object full = summary(readBoard.call(JSON.toJson(Map.of("action", "get", "boardId", id))));
                if (full != null) {
                    return full;
                }
            }
        } catch (RuntimeException e) {
            log.warn("Could not read lists of a Trello board: {}", e.getClass().getSimpleName());
        }
        return board;
    }

    static Object summary(String result) {
        return idsAndNames(parse(result));
    }

    static List<?> boards(Object summary) {
        if (summary instanceof Map<?, ?> map) {
            if (map.get("boards") instanceof List<?> boards) {
                return boards;
            }
            return map.values().stream().map(TrelloMcpService::boards).filter(list -> !list.isEmpty())
                    .findFirst().orElse(List.of());
        }
        if (summary instanceof List<?> list) {
            return list.stream().map(TrelloMcpService::boards).filter(found -> !found.isEmpty())
                    .findFirst().orElse(List.of());
        }
        return List.of();
    }

    static Object idsAndNames(Object value) {
        if (value instanceof String text && (text.startsWith("{") || text.startsWith("["))) {
            Object parsed = parse(text);
            return parsed instanceof String ? null : idsAndNames(parsed);
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> kept = new LinkedHashMap<>();
            map.forEach((key, child) -> {
                if (KEPT_FIELDS.contains(key) && (child instanceof String || child instanceof Number)) {
                    kept.put(key.toString(), child);
                } else {
                    Object trimmed = idsAndNames(child);
                    if (trimmed != null) {
                        kept.put(key.toString(), trimmed);
                    }
                }
            });
            return kept.isEmpty() ? null : kept;
        }
        if (value instanceof List<?> list) {
            List<Object> kept = list.stream().map(TrelloMcpService::idsAndNames).filter(Objects::nonNull).toList();
            return kept.isEmpty() ? null : kept;
        }
        return null;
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
