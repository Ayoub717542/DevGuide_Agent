package com.example.DevTutor.tools;

import com.example.DevTutor.entity.User;
import com.example.DevTutor.repository.UserRepository;
import com.example.DevTutor.service.UsageLimitService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
public class GithubApiTools {

    public static final String GITHUB_ALLOWED = "githubAllowed";

    private static final int MAX_RESULTS = 5;
    private static final int MAX_PER_PAGE = 10;
    private static final int MAX_ANSWER_CHARS = 3_000;
    private static final int MAX_ERROR_CHARS = 300;
    private static final String SAFE_VALUE = "[A-Za-z0-9._-]+";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{[^}]+}");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Set<String> DROPPED_FIELDS = Set.of(
            "url", "node_id", "gravatar_id", "_links", "permissions", "reactions",
            "verification", "tree", "parents", "performed_via_github_app", "sub_issues_summary");

    public record Endpoint(String path, String summary, List<String> params) {
    }

    private final List<Endpoint> endpoints;
    private final Map<Endpoint, Pattern> pathPatterns = new HashMap<>();
    private final UserRepository userRepository;
    private final UsageLimitService usageLimitService;
    private final String sharedToken;
    private final RestClient github = RestClient.create();

    public GithubApiTools(UserRepository userRepository, UsageLimitService usageLimitService,
                          @Value("${github.token}") String sharedToken) {
        this.userRepository = userRepository;
        this.usageLimitService = usageLimitService;
        this.sharedToken = sharedToken;
        try (InputStream in = new ClassPathResource("github/github-api-get.json").getInputStream()) {
            endpoints = Arrays.asList(JsonMapper.builder().build().readValue(in, Endpoint[].class));
        } catch (IOException e) {
            throw new IllegalStateException("Could not read github/github-api-get.json", e);
        }
        for (Endpoint endpoint : endpoints) {
            pathPatterns.put(endpoint, pathPattern(endpoint.path()));
        }
    }

    @Tool(description = """
            Search the GitHub REST API for read-only (GET) endpoints about repos, issues and pull requests.
            Give a few words like "list my issues" or "repository commits".
            Returns up to 5 matching endpoints with their path, summary and parameter names.
            """)
    public List<Endpoint> searchGithubApi(
            @ToolParam(description = "A few words describing what you want from GitHub")
            String query
    ) {
        List<String> words = Arrays.stream(query.toLowerCase(Locale.ROOT).split("\\W+"))
                .filter(word -> word.length() > 1)
                .toList();
        return endpoints.stream()
                .filter(endpoint -> score(endpoint, words) > 0)
                .sorted(Comparator.comparingInt((Endpoint endpoint) -> score(endpoint, words)).reversed())
                .limit(MAX_RESULTS)
                .toList();
    }

    @Tool(description = """
            Call one read-only GitHub REST API endpoint found with searchGithubApi.
            Fill in the path placeholders with real values, for example /repos/octocat/hello-world/issues.
            Put query parameters (like state or per_page) in params. Returns GitHub's JSON answer.
            """)
    public Map<String, Object> callGithubApi(
            @ToolParam(description = "The endpoint path with real values, starting with /")
            String path,

            @ToolParam(description = "Query parameters from the endpoint's params list", required = false)
            Map<String, String> params,

            ToolContext toolContext
    ) {
        URI uri;
        try {
            uri = checkedUri(path, params);
        } catch (IllegalArgumentException e) {
            return Map.of("success", false, "error", e.getMessage());
        }
        Optional<User> user = currentUser(toolContext);
        if (user.isEmpty()) {
            return Map.of("success", false, "error", "No logged-in student.");
        }
        Optional<String> userToken = user.map(User::getGithubToken).filter(token -> !token.isBlank());
        if (userToken.isEmpty() && isMyAccountPath(path)) {
            return Map.of("success", false,
                    "error", "The student has not connected GitHub. Ask them to connect GitHub in Settings.");
        }
        if (isOwnGithubPath(path, user.get().getGithubLogin()) && !githubAllowed(toolContext, user.get().getEmail())) {
            return Map.of("success", false,
                    "error", "The student used all free GitHub messages for today. Tell them it resets at "
                            + "midnight UTC, or they can upgrade to DevGuide Pro.");
        }
        try {
            String body = github.get()
                    .uri(uri)
                    .header("Authorization", "Bearer " + userToken.orElse(sharedToken))
                    .header("Accept", "application/vnd.github+json")
                    .header("X-GitHub-Api-Version", "2026-03-10")
                    .retrieve()
                    .body(String.class);
            String answer = body == null ? "" : shrink(body);
            boolean cut = answer.length() > MAX_ANSWER_CHARS;
            return Map.of(
                    "success", true,
                    "answer", cut ? answer.substring(0, MAX_ANSWER_CHARS) : answer,
                    "cut", cut);
        } catch (RestClientResponseException e) {
            log.warn("GitHub API call failed: {} {}", e.getStatusCode(), uri.getPath());
            return Map.of("success", false, "error", errorText(e.getStatusCode().value(), e.getResponseBodyAsString()));
        }
    }

    static String errorText(int status, String body) {
        String text = "GitHub answered " + status;
        if (body == null || body.isBlank()) {
            return text;
        }
        String details = body.replaceAll("\\s+", " ").trim();
        return text + ": " + (details.length() > MAX_ERROR_CHARS ? details.substring(0, MAX_ERROR_CHARS) : details);
    }

    URI checkedUri(String path, Map<String, String> params) {
        if (path == null || Arrays.asList(path.split("/")).stream().anyMatch(s -> s.equals(".") || s.equals(".."))) {
            throw new IllegalArgumentException("Path is not allowed");
        }
        Endpoint endpoint = endpoints.stream()
                .filter(e -> pathPatterns.get(e).matcher(path).matches())
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Path is not in the GitHub API list. Use searchGithubApi first."));

        Map<String, String> query = new HashMap<>(params == null ? Map.of() : params);
        for (String name : query.keySet()) {
            if (!endpoint.params().contains(name)) {
                throw new IllegalArgumentException("Unknown parameter: " + name);
            }
        }
        if (endpoint.params().contains("per_page")) {
            query.put("per_page", String.valueOf(perPage(query.get("per_page"))));
        }

        UriComponentsBuilder builder = UriComponentsBuilder.newInstance()
                .scheme("https")
                .host("api.github.com")
                .path(path);
        query.forEach(builder::queryParam);
        return builder.build().encode().toUri();
    }

    static String shrink(String json) {
        try {
            JsonNode root = JSON.readTree(json);
            clean(root);
            return JSON.writeValueAsString(root);
        } catch (RuntimeException e) {
            return json;
        }
    }

    private static void clean(JsonNode node) {
        if (node instanceof ArrayNode array) {
            array.forEach(GithubApiTools::clean);
            return;
        }
        if (!(node instanceof ObjectNode object)) {
            return;
        }
        for (String name : new ArrayList<>(object.propertyNames())) {
            JsonNode child = object.get(name);
            if (DROPPED_FIELDS.contains(name) || (name.endsWith("_url") && !name.equals("html_url"))) {
                object.remove(name);
            } else if (child.isObject() && child.has("login")) {
                object.put(name, child.get("login").asString());
            } else {
                clean(child);
            }
        }
    }

    static boolean isMyAccountPath(String path) {
        return path.equals("/issues") || path.equals("/user") || path.startsWith("/user/");
    }

    static boolean isOwnGithubPath(String path, String githubLogin) {
        if (isMyAccountPath(path)) {
            return true;
        }
        return githubLogin != null
                && path.toLowerCase(Locale.ROOT).startsWith("/repos/" + githubLogin.toLowerCase(Locale.ROOT) + "/");
    }

    @SuppressWarnings("unchecked")
    private boolean githubAllowed(ToolContext toolContext, String email) {
        Object saved = toolContext.getContext().get(GITHUB_ALLOWED);
        if (!(saved instanceof AtomicReference<?>)) {
            return usageLimitService.useOneGithubMessage(email);
        }
        AtomicReference<Boolean> allowed = (AtomicReference<Boolean>) saved;
        if (allowed.get() == null) {
            allowed.set(usageLimitService.useOneGithubMessage(email));
        }
        return allowed.get();
    }

    private Optional<User> currentUser(ToolContext toolContext) {
        Object email = toolContext == null ? null : toolContext.getContext().get("userEmail");
        if (email == null) {
            return Optional.empty();
        }
        return userRepository.findByEmail(email.toString());
    }

    private static int perPage(String value) {
        try {
            return Math.min(Math.max(Integer.parseInt(value), 1), MAX_PER_PAGE);
        } catch (NumberFormatException e) {
            return MAX_PER_PAGE;
        }
    }

    private static Pattern pathPattern(String specPath) {
        StringBuilder regex = new StringBuilder();
        Matcher matcher = PLACEHOLDER.matcher(specPath);
        int last = 0;
        while (matcher.find()) {
            regex.append(Pattern.quote(specPath.substring(last, matcher.start()))).append(SAFE_VALUE);
            last = matcher.end();
        }
        regex.append(Pattern.quote(specPath.substring(last)));
        return Pattern.compile(regex.toString());
    }

    private static int score(Endpoint endpoint, List<String> words) {
        String text = (endpoint.summary() + " " + endpoint.path()).toLowerCase(Locale.ROOT);
        return (int) words.stream().filter(text::contains).count();
    }
}
