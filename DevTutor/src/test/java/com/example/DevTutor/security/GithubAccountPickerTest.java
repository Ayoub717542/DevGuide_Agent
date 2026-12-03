package com.example.DevTutor.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GithubAccountPickerTest {

    private final OAuth2AuthorizationRequestResolver resolver = SecurityConfig.githubAccountPicker(
            new InMemoryClientRegistrationRepository(
                    CommonOAuth2Provider.GITHUB.getBuilder("github").clientId("id").clientSecret("secret").build(),
                    CommonOAuth2Provider.GOOGLE.getBuilder("google").clientId("id").clientSecret("secret").build()));

    @Test
    void githubAlwaysShowsTheAccountPicker() {
        OAuth2AuthorizationRequest request = resolve("github");

        assertEquals("select_account", request.getAdditionalParameters().get("prompt"));
        assertTrue(request.getAuthorizationRequestUri().contains("prompt=select_account"));
        assertNotNull(request.getState());
    }

    @Test
    void googleLinkIsUnchanged() {
        OAuth2AuthorizationRequest request = resolve("google");

        assertFalse(request.getAdditionalParameters().containsKey("prompt"));
        assertFalse(request.getAuthorizationRequestUri().contains("prompt="));
    }

    private OAuth2AuthorizationRequest resolve(String provider) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/" + provider);
        request.setServletPath("/oauth2/authorization/" + provider);
        return resolver.resolve(request);
    }
}
