package com.example.DevTutor.service;

import com.example.DevTutor.entity.User;
import com.example.DevTutor.enums.Roles;
import com.example.DevTutor.enums.SubscriptionStatus;
import com.example.DevTutor.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsageLimitServiceTest {

    private static final String EMAIL = "user@test.com";

    @Mock
    private UserRepository userRepository;

    private UsageLimitService service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new UsageLimitService(userRepository, 20, 30, 2);
        user = new User();
        user.setId(7L);
        user.setEmail(EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
    }

    @Test
    void freeUserUsesFreeLimitAndUtcDate() {
        when(userRepository.useOneMessage(anyLong(), any(), anyInt())).thenReturn(1);

        assertFalse(service.useOneMessage(EMAIL));
        verify(userRepository).useOneMessage(7L, LocalDate.now(ZoneOffset.UTC), 20);
    }

    @Test
    void proUserUsesProLimit() {
        user.setSubscriptionStatus(SubscriptionStatus.ACTIVE);
        when(userRepository.useOneMessage(anyLong(), any(), anyInt())).thenReturn(1);

        assertTrue(service.useOneMessage(EMAIL));
        verify(userRepository).useOneMessage(eq(7L), any(), eq(30));
    }

    @Test
    void adminIsNeverCounted() {
        user.setRole(Roles.ADMIN);

        assertTrue(service.useOneMessage(EMAIL));
        verify(userRepository, never()).useOneMessage(anyLong(), any(), anyInt());
    }

    @Test
    void limitReachedReturns429() {
        when(userRepository.useOneMessage(anyLong(), any(), anyInt())).thenReturn(0);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.useOneMessage(EMAIL));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS.value(), ex.getStatusCode().value());
    }

    @Test
    void freeUserCanUploadFirstPdfOfTheDay() {
        when(userRepository.usePdfUpload(7L, LocalDate.now(ZoneOffset.UTC))).thenReturn(1);

        service.useOnePdfUpload(EMAIL);
    }

    @Test
    void freeUserSecondPdfOfTheDayReturns403() {
        when(userRepository.usePdfUpload(anyLong(), any())).thenReturn(0);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.useOnePdfUpload(EMAIL));

        assertEquals(HttpStatus.FORBIDDEN.value(), ex.getStatusCode().value());
    }

    @Test
    void freeUserGetsTwoGithubMessagesThenIsRefused() {
        when(userRepository.useGithubMessage(7L, LocalDate.now(ZoneOffset.UTC), 2)).thenReturn(1, 1, 0);

        assertTrue(service.useOneGithubMessage(EMAIL));
        assertTrue(service.useOneGithubMessage(EMAIL));
        assertFalse(service.useOneGithubMessage(EMAIL));
    }

    @Test
    void proAndAdminGithubMessagesAreNeverCounted() {
        user.setSubscriptionStatus(SubscriptionStatus.ACTIVE);
        assertTrue(service.useOneGithubMessage(EMAIL));
        user.setSubscriptionStatus(null);
        user.setRole(Roles.ADMIN);
        assertTrue(service.useOneGithubMessage(EMAIL));

        verify(userRepository, never()).useGithubMessage(anyLong(), any(), anyInt());
    }

    @Test
    void proAndAdminPdfUploadsAreNeverCounted() {
        user.setSubscriptionStatus(SubscriptionStatus.ACTIVE);
        service.useOnePdfUpload(EMAIL);
        user.setSubscriptionStatus(null);
        user.setRole(Roles.ADMIN);
        service.useOnePdfUpload(EMAIL);

        verify(userRepository, never()).usePdfUpload(anyLong(), any());
    }
}
