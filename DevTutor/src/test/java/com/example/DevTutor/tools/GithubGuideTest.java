package com.example.DevTutor.tools;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GithubGuideTest {

    private static final Pattern GUIDE_PATH = Pattern.compile("`(/[^`\\s]*)`");

    @Test
    void everyEndpointInTheGuideIsInTheAllowedList() throws IOException {
        String guide = new ClassPathResource("guide-github.txt").getContentAsString(StandardCharsets.UTF_8);
        Set<String> allowed;
        try (InputStream in = new ClassPathResource("github/github-api-get.json").getInputStream()) {
            allowed = Arrays.stream(JsonMapper.builder().build().readValue(in, GithubApiTools.Endpoint[].class))
                    .map(GithubApiTools.Endpoint::path)
                    .collect(Collectors.toSet());
        }

        List<String> guidePaths = new ArrayList<>();
        Matcher matcher = GUIDE_PATH.matcher(guide);
        while (matcher.find()) {
            guidePaths.add(matcher.group(1));
        }

        assertTrue(guidePaths.size() >= 10, "Expected the guide to list endpoints, found " + guidePaths);
        List<String> missing = guidePaths.stream().filter(path -> !allowed.contains(path)).toList();
        assertEquals(List.of(), missing, "Paths in guide-github.txt that are not in github-api-get.json");
    }
}
