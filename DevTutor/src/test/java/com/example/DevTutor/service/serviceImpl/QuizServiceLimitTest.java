package com.example.DevTutor.service.serviceImpl;

import com.example.DevTutor.entity.Conversation;
import com.example.DevTutor.repository.ChallengeRepository;
import com.example.DevTutor.repository.ConversationRepository;
import com.example.DevTutor.repository.LearnerPreferencesRepository;
import com.example.DevTutor.repository.QuizResultRepository;
import com.example.DevTutor.service.ChallengeRunner;
import com.example.DevTutor.service.UsageLimitService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class QuizServiceLimitTest {

    private static final String EMAIL = "student@test.com";

    private final ChatClient chatClient = mock(ChatClient.class);
    private final ChatMemory chatMemory = mock(ChatMemory.class);
    private final ConversationRepository conversationRepository = mock(ConversationRepository.class);
    private final UsageLimitService usageLimitService = mock(UsageLimitService.class);
    private QuizServiceImpl service;

    @BeforeEach
    void setUp() {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        when(builder.build()).thenReturn(chatClient);
        service = new QuizServiceImpl(builder, chatMemory, conversationRepository,
                mock(QuizResultRepository.class), mock(ChallengeRepository.class), mock(ChallengeRunner.class),
                mock(LearnerPreferencesRepository.class), usageLimitService);

        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(EMAIL, null));
        when(conversationRepository.findByIdAndCreatedByEmail(1L, EMAIL))
                .thenReturn(Optional.of(new Conversation()));
        doThrow(new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "limit"))
                .when(usageLimitService).useOneMessage(EMAIL);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void quizAtLimitIsRefusedBeforeAnyAiCall() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.generateQuiz(1L));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS.value(), ex.getStatusCode().value());
        verify(usageLimitService).useOneMessage(EMAIL);
        verifyNoInteractions(chatClient, chatMemory);
    }

    @Test
    void challengeAtLimitIsRefusedBeforeAnyAiCall() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.createChallenge(1L));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS.value(), ex.getStatusCode().value());
        verify(usageLimitService).useOneMessage(EMAIL);
        verifyNoInteractions(chatClient, chatMemory);
    }
}
