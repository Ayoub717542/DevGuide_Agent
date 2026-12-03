package com.example.DevTutor.config;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.model.tool.autoconfigure.ToolCallingAutoConfiguration;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolCallLimitTest {

    private static final String KEY = "spring.ai.tools.limits.";

    @Test
    void seventhToolCallInOneQuestionIsRefusedAndTheModelIsTold() throws IOException {
        Properties properties = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));
        AtomicInteger realCalls = new AtomicInteger();
        FunctionToolCallback<Map<String, String>, String> tool = FunctionToolCallback
                .builder("callGithubApi", (Function<Map<String, String>, String>) input -> "call " + realCalls.incrementAndGet())
                .inputType(Map.class)
                .build();

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ToolCallingAutoConfiguration.class))
                .withPropertyValues(
                        KEY + "max-total-tool-calls=" + properties.getProperty(KEY + "max-total-tool-calls"),
                        KEY + "on-limit-exceeded=" + properties.getProperty(KEY + "on-limit-exceeded"))
                .run(context -> {
                    ToolCallingManager manager = context.getBean(ToolCallingManager.class);
                    ToolCallingChatOptions options = ToolCallingChatOptions.builder().toolCallbacks(tool).build();
                    List<Message> history = new ArrayList<>(List.of(new UserMessage("How many open issues?")));

                    String lastResult = null;
                    for (int i = 1; i <= 7; i++) {
                        AssistantMessage request = AssistantMessage.builder()
                                .toolCalls(List.of(new AssistantMessage.ToolCall("id" + i, "function", "callGithubApi", "{}")))
                                .build();
                        ToolExecutionResult result = manager.executeToolCalls(
                                new Prompt(history, options), new ChatResponse(List.of(new Generation(request))));
                        history = new ArrayList<>(result.conversationHistory());
                        ToolResponseMessage response = (ToolResponseMessage) history.getLast();
                        lastResult = response.getResponses().getFirst().responseData();
                    }

                    assertEquals(6, realCalls.get());
                    assertTrue(lastResult.contains("Total tool call limit (6) exceeded"), lastResult);
                });
    }
}
