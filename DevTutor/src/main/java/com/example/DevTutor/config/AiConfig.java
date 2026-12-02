package com.example.DevTutor.config;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.memory.repository.jdbc.JdbcChatMemoryRepository;
import org.springframework.ai.mcp.ToolContextToMcpMetaConverter;
import org.springframework.ai.model.google.genai.autoconfigure.chat.GoogleGenAiConnectionProperties;
import org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
public class AiConfig {
    @Bean
    public Client googleGenAiClient(GoogleGenAiConnectionProperties properties) {
        return geminiClient(properties.getApiKey());
    }

    @Bean
    public ChatModel paidChatModel(
            @Value("${app.ai.paid-gemini-api-key}") String paidApiKey,
            GoogleGenAiChatModel freeGemini,
            ToolCallingManager toolCallingManager) {
        return GoogleGenAiChatModel.builder()
                .genAiClient(geminiClient(paidApiKey))
                .options(freeGemini.getOptions().mutate().build())
                .toolCallingManager(toolCallingManager)
                .build();
    }

    private static Client geminiClient(String apiKey) {
        return Client.builder()
                .apiKey(apiKey)
                .httpOptions(HttpOptions.builder()
                        .timeout(60_000)
                        .retryOptions(HttpRetryOptions.builder().attempts(1).build())
                        .build())
                .build();
    }

    @Bean
    public ChatMemory chatMemory(
            JdbcChatMemoryRepository chatMemoryRepository) {
        return  MessageWindowChatMemory.builder()
                .chatMemoryRepository(chatMemoryRepository)
                .maxMessages(10)
                .build();
    }

    @Bean
    public ToolContextToMcpMetaConverter toolContextToMcpMetaConverter() {
        return ToolContextToMcpMetaConverter.noOp();
    }

    @Bean
    public ToolExecutionExceptionProcessor toolExecutionExceptionProcessor() {
        return exception -> {
            log.warn("Tool call failed", exception);
            return """
                {"success": false,
                 "error": "The tool call failed. Try a different query, or answer without it and say the documentation could not be checked."}
                """;
        };
    }
}