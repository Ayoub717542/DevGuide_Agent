package com.example.DevTutor.tools;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolGroupAdvisorTest {

    private final AtomicInteger boardCalls = new AtomicInteger();
    private final AtomicInteger trelloLoads = new AtomicInteger();
    private final ToolCallback enableTools = tool("enableTools", input -> "{\"enabled\":[\"trello_read\"]}");
    private final ToolCallback readBoard = tool("trelloReadBoard", input -> {
        boardCalls.incrementAndGet();
        return "{\"boards\":[\"Java\"]}";
    });

    private static ToolCallback tool(String name, Function<Map<String, Object>, String> body) {
        return FunctionToolCallback.builder(name, body).description(name).inputType(Map.class).build();
    }

    private static ChatResponse toolCall(String name) {
        return new ChatResponse(List.of(new Generation(AssistantMessage.builder()
                .toolCalls(List.of(new AssistantMessage.ToolCall("id-" + name, "function", name, "{}")))
                .build())));
    }

    private static ChatResponse text(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    private static class ScriptedModel implements ChatModel {

        private final boolean asksForTrello;
        private final List<List<String>> toolsPerRound = new ArrayList<>();

        ScriptedModel(boolean asksForTrello) {
            this.asksForTrello = asksForTrello;
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            ToolCallingChatOptions options = (ToolCallingChatOptions) prompt.getOptions();
            toolsPerRound.add(options.getToolCallbacks().stream()
                    .map(tool -> tool.getToolDefinition().name()).sorted().collect(Collectors.toList()));
            Message last = prompt.getInstructions().getLast();
            if (last instanceof UserMessage) {
                return asksForTrello ? toolCall("enableTools") : text("No tools needed");
            }
            ToolResponseMessage response = (ToolResponseMessage) last;
            return "enableTools".equals(response.getResponses().getFirst().name())
                    ? toolCall("trelloReadBoard")
                    : text("Here are your boards");
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            return Flux.just(call(prompt));
        }

        @Override
        public ChatOptions getOptions() {
            return ToolCallingChatOptions.builder().build();
        }
    }

    private ChatClient.ChatClientRequestSpec request(ScriptedModel model) {
        return ChatClient.builder(model)
                .defaultAdvisors(new ToolGroupAdvisor(ToolCallingManager.builder().build()))
                .build()
                .prompt()
                .user("werini les tableaux dyali")
                .tools(enableTools)
                .advisors(a -> a.param(ToolGroupAdvisor.GROUP_TOOLS, Map.of("trello_read", (Supplier<List<ToolCallback>>) () -> {
                    trelloLoads.incrementAndGet();
                    return List.of(readBoard);
                })));
    }

    @Test
    void enabledGroupToolsAreAddedForTheNextRoundAndReallyRun() {
        ScriptedModel model = new ScriptedModel(true);

        String answer = request(model).call().content();

        assertEquals("Here are your boards", answer);
        assertEquals(1, boardCalls.get());
        assertEquals(List.of("enableTools"), model.toolsPerRound.get(0));
        assertEquals(List.of("enableTools", "trelloReadBoard"), model.toolsPerRound.get(1));
    }

    @Test
    void streamingAddsEnabledGroupToolsToo() {
        ScriptedModel model = new ScriptedModel(true);

        String answer = request(model).stream().content().collect(Collectors.joining()).block();

        assertEquals("Here are your boards", answer);
        assertEquals(1, boardCalls.get());
        assertEquals(List.of("enableTools", "trelloReadBoard"), model.toolsPerRound.get(1));
    }

    @Test
    void groupToolsAreNeverAddedWithoutEnableTools() {
        ScriptedModel model = new ScriptedModel(false);

        String answer = request(model).call().content();

        assertEquals("No tools needed", answer);
        assertEquals(0, boardCalls.get());
        assertEquals(0, trelloLoads.get());
        assertEquals(List.of(List.of("enableTools")), model.toolsPerRound);
    }

    @Test
    void onlyEnableToolsResultsOfTheCurrentQuestionCount() {
        List<Message> history = List.of(
                new UserMessage("earlier question"),
                ToolResponseMessage.builder().responses(List.of(
                        new ToolResponseMessage.ToolResponse("1", "enableTools", "{\"enabled\":[\"github\"]}"))).build(),
                new UserMessage("new question"),
                ToolResponseMessage.builder().responses(List.of(
                        new ToolResponseMessage.ToolResponse("2", "enableTools", "{\"enabled\":[\"trello_read\"]}"),
                        new ToolResponseMessage.ToolResponse("3", "trelloReadBoard", "{\"enabled\":[\"image\"]}"),
                        new ToolResponseMessage.ToolResponse("4", "enableTools", "not json"))).build());

        assertEquals(java.util.Set.of("trello_read"), ToolGroupAdvisor.enabledGroups(history));
        assertTrue(ToolGroupAdvisor.enabledGroups(List.of(new UserMessage("hi"))).isEmpty());
        assertFalse(ToolGroupAdvisor.enabledGroups(history).contains("github"));
    }
}
