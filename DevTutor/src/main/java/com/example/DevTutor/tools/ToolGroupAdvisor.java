package com.example.DevTutor.tools;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.util.JsonHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

public class ToolGroupAdvisor extends ToolCallingAdvisor {

    private static final JsonHelper JSON = new JsonHelper();

    public static final String GROUP_TOOLS = "toolGroupTools";
    public static final String ENABLE_TOOLS = "enableTools";

    public ToolGroupAdvisor(ToolCallingManager toolCallingManager) {
        super(toolCallingManager, DEFAULT_TOOL_EXECUTION_ELIGIBILITY_CHECKER, DEFAULT_ORDER, true);
    }

    @Override
    public String getName() {
        return "Tool Group Advisor";
    }

    @Override
    protected ChatClientRequest doBeforeCall(ChatClientRequest request, CallAdvisorChain chain) {
        return withEnabledGroups(request);
    }

    @Override
    protected ChatClientRequest doBeforeStream(ChatClientRequest request, StreamAdvisorChain chain) {
        return withEnabledGroups(request);
    }

    private static ChatClientRequest withEnabledGroups(ChatClientRequest request) {
        if (!(request.context().get(GROUP_TOOLS) instanceof Map<?, ?> groupTools)
                || !(request.prompt().getOptions() instanceof ToolCallingChatOptions options)) {
            return request;
        }
        Set<String> groups = enabledGroups(request.prompt().getInstructions());
        if (groups.isEmpty()) {
            return request;
        }

        List<ToolCallback> tools = new ArrayList<>(
                options.getToolCallbacks() == null ? List.of() : options.getToolCallbacks());
        Set<String> names = new HashSet<>();
        tools.forEach(tool -> names.add(tool.getToolDefinition().name()));
        int before = tools.size();
        for (String group : groups) {
            if (groupTools.get(group) instanceof Supplier<?> supplier && supplier.get() instanceof List<?> groupList) {
                for (Object item : groupList) {
                    if (item instanceof ToolCallback tool && names.add(tool.getToolDefinition().name())) {
                        tools.add(tool);
                    }
                }
            }
        }
        if (tools.size() == before) {
            return request;
        }

        ToolCallingChatOptions withGroups = options.mutate().toolCallbacks(tools).build();
        return request.mutate()
                .prompt(request.prompt().mutate().chatOptions(withGroups).build())
                .build();
    }

    static Set<String> enabledGroups(List<Message> instructions) {
        int lastUser = -1;
        for (int i = 0; i < instructions.size(); i++) {
            if (instructions.get(i) instanceof UserMessage) {
                lastUser = i;
            }
        }
        Set<String> groups = new LinkedHashSet<>();
        for (Message message : instructions.subList(lastUser + 1, instructions.size())) {
            if (message instanceof ToolResponseMessage toolResponses) {
                for (ToolResponseMessage.ToolResponse response : toolResponses.getResponses()) {
                    if (ENABLE_TOOLS.equals(response.name())) {
                        String group = enabledGroup(response.responseData());
                        if (group != null) {
                            groups.add(group);
                        }
                    }
                }
            }
        }
        return groups;
    }

    private static String enabledGroup(String responseData) {
        try {
            Object enabled = JSON.fromJson(responseData, Map.class).get("enabled");
            return enabled == null ? null : enabled.toString();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
