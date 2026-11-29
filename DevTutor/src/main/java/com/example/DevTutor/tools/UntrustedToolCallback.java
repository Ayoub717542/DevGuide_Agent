package com.example.DevTutor.tools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.ai.util.JsonHelper;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public record UntrustedToolCallback(ToolCallback tool) implements ToolCallback {

    private static final JsonHelper JSON = new JsonHelper();

    private static final Logger log = LoggerFactory.getLogger(UntrustedToolCallback.class);

    public static List<ToolCallback> wrap(List<ToolCallback> tools) {
        return tools.stream().<ToolCallback>map(UntrustedToolCallback::new).toList();
    }

    public static ToolCallbackProvider wrap(ToolCallbackProvider provider) {
        return () -> wrap(Arrays.asList(provider.getToolCallbacks())).toArray(ToolCallback[]::new);
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return tool.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return tool.getToolMetadata();
    }

    @Override
    public String call(String input) {
        return box(logged(input, () -> tool.call(input)));
    }

    @Override
    public String call(String input, ToolContext context) {
        return box(logged(input, () -> tool.call(input, context)));
    }

    public static String clean(String text) {
        return text.replaceAll("(?i)<\\s*/?\\s*untrusted_(tool_output|documents)\\s*>", "");
    }

    private String logged(String input, Supplier<String> call) {
        long start = System.nanoTime();
        String name = tool.getToolDefinition().name();
        try {
            String result = call.get();
            log.info("Tool call: name={}, path={}, success={}, resultChars={}, timeMs={}",
                    name, path(input), !result.contains("\"success\":false"), result.length(),
                    (System.nanoTime() - start) / 1_000_000);
            return result;
        } catch (RuntimeException e) {
            log.info("Tool call: name={}, path={}, success=false, error={}, timeMs={}",
                    name, path(input), e.getClass().getSimpleName(), (System.nanoTime() - start) / 1_000_000);
            throw e;
        }
    }

    static String path(String input) {
        try {
            Object path = JSON.fromJson(input, Map.class).get("path");
            return path == null ? null : path.toString();
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static String box(String result) {
        return JSON.toJson(Map.of("untrusted_tool_output", clean(result)));
    }
}
