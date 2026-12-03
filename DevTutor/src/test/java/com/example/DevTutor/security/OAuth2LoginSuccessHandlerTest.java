package com.example.DevTutor.security;

import com.example.DevTutor.entity.User;
import com.example.DevTutor.repository.UserRepository;
import com.example.DevTutor.service.EmailVerificationService;
import com.example.DevTutor.service.RefreshTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OAuth2LoginSuccessHandlerTest {

    private static final String EMAIL = "ali@mail.com";
    private static final String REDIRECT = "http://localhost:5173/oauth/callback";

    @Mock
    private OAuth2AuthorizedClientService authorizedClientService;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private EmailVerificationService emailVerificationService;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private GithubConnectCodes githubConnectCodes;

    @InjectMocks
    private OAuth2LoginSuccessHandler handler;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(handler, "redirectUrl", REDIRECT);
        OAuth2AuthorizedClient client = mock(OAuth2AuthorizedClient.class);
        lenient().when(client.getAccessToken()).thenReturn(new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER, "google-token", Instant.now(), Instant.now().plusSeconds(60)));
        lenient().when(authorizedClientService.loadAuthorizedClient("google", "123")).thenReturn(client);
    }

    private static OAuth2AuthenticationToken googleLogin(boolean emailVerified) {
        DefaultOAuth2User profile = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("OAUTH2_USER")),
                Map.of("sub", "123", "email", EMAIL, "email_verified", emailVerified, "name", "Ali"),
                "sub");
        return new OAuth2AuthenticationToken(profile, profile.getAuthorities(), "google");
    }

    @Test
    void blocksLinkingToUnverifiedPasswordAccount() throws Exception {
        User existing = new User();
        existing.setEmail(EMAIL);
        existing.setEmailVerified(false);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(existing));
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, googleLogin(true));

        assertEquals(REDIRECT + "#error=verify_email_first", response.getRedirectedUrl());
        verify(userRepository, never()).save(any());
        verify(refreshTokenService, never()).create(any());
        verify(emailVerificationService).resend(EMAIL, "127.0.0.1");
    }

    @Test
    void rejectsUnverifiedGoogleEmail() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, googleLogin(false));

        assertEquals(REDIRECT + "#error=no_email", response.getRedirectedUrl());
        verify(userRepository, never()).findByEmail(any());
    }

    @Test
    void newOAuthUserIsMarkedVerified() throws Exception {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(refreshTokenService.create(any())).thenReturn("refresh");
        when(refreshTokenService.cookie("refresh")).thenReturn(ResponseCookie.from("refresh_token", "refresh").build());
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, googleLogin(true));

        assertEquals(REDIRECT, response.getRedirectedUrl());
        assertEquals("refresh_token=refresh", response.getHeader(HttpHeaders.SET_COOKIE));
        verify(userRepository).save(argThat(User::isEmailVerified));
    }

    private OAuth2AuthenticationToken githubLogin() {
        OAuth2AuthorizedClient client = mock(OAuth2AuthorizedClient.class);
        when(client.getAccessToken()).thenReturn(new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER, "github-token", Instant.now(), Instant.now().plusSeconds(60)));
        when(authorizedClientService.loadAuthorizedClient("github", "ali-dev")).thenReturn(client);
        DefaultOAuth2User profile = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("OAUTH2_USER")),
                Map.of("login", "ali-dev", "email", "ali@work.com"),
                "login");
        return new OAuth2AuthenticationToken(profile, profile.getAuthorities(), "github");
    }

    @Test
    void connectLinksGithubToCodeOwnerEvenWithOtherEmail() throws Exception {
        User current = new User();
        current.setEmail(EMAIL);
        when(githubConnectCodes.present(any())).thenReturn(true);
        when(githubConnectCodes.consume(any())).thenReturn(Optional.of(5L));
        when(githubConnectCodes.clearCookie()).thenReturn(ResponseCookie.from("github_connect", "").build());
        when(userRepository.findById(5L)).thenReturn(Optional.of(current));
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, githubLogin());

        assertEquals(REDIRECT, response.getRedirectedUrl());
        assertEquals("github-token", current.getGithubToken());
        assertEquals("ali-dev", current.getGithubLogin());
        assertEquals("github_connect=", response.getHeader(HttpHeaders.SET_COOKIE));
        verify(userRepository).save(current);
        verify(userRepository, never()).findByEmail(any());
        verify(refreshTokenService, never()).create(any());
    }

    @Test
    void expiredConnectCodeSavesNothing() throws Exception {
        when(githubConnectCodes.present(any())).thenReturn(true);
        when(githubConnectCodes.consume(any())).thenReturn(Optional.empty());
        when(githubConnectCodes.clearCookie()).thenReturn(ResponseCookie.from("github_connect", "").build());
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), response, githubLogin());

        assertEquals(REDIRECT + "#error=connect_expired", response.getRedirectedUrl());
        verify(userRepository, never()).save(any());
        verify(refreshTokenService, never()).create(any());
    }
}
