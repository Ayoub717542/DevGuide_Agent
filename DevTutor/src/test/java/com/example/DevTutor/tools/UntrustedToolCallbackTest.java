package com.example.DevTutor.tools;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class UntrustedToolCallbackTest {

    @Test
    void logsOnlyThePathOfAGithubCall() {
        assertEquals("/repos/spring-projects/spring-ai",
                UntrustedToolCallback.path("{\"path\":\"/repos/spring-projects/spring-ai\",\"params\":{\"state\":\"open\"}}"));
    }

    @Test
    void inputWithoutPathOrInvalidJsonLogsNoPath() {
        assertNull(UntrustedToolCallback.path("{\"query\":\"list issues\"}"));
        assertNull(UntrustedToolCallback.path("not json"));
        assertNull(UntrustedToolCallback.path(null));
    }
}
