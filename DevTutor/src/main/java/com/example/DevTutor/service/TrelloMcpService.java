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

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class TrelloMcpService {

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
