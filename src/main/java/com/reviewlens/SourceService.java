package com.reviewlens;

import com.fasterxml.jackson.databind.JsonNode;
import com.reviewlens.Models.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

import java.util.*;
import java.util.concurrent.*;

@Service
public class SourceService {
    private final RestClient http;
    private final String tavilyKey;
    private final String youtubeKey;

    public SourceService(RestClient http,
                         @Value("${app.tavily-key}") String tavilyKey,
                         @Value("${app.youtube-key}") String youtubeKey) {
        this.http = http;
        this.tavilyKey = tavilyKey;
        this.youtubeKey = youtubeKey;
    }

    public boolean configured() {
        return !tavilyKey.isBlank() || !youtubeKey.isBlank();
    }

    public SourceResult collect(String product) {
        List<String> warnings = Collections.synchronizedList(new ArrayList<>());
        List<CompletableFuture<List<Evidence>>> jobs = new ArrayList<>();

        if (!tavilyKey.isBlank()) {
            jobs.add(task("Reddit", warnings, () -> search("Reddit",
                    product + " review long term problems", List.of("reddit.com"))));
            jobs.add(task("Web reviews", warnings, () -> search("Web",
                    product + " review pros cons", List.of())));
            jobs.add(task("Alternatives", warnings, () -> search("Alternatives",
                    "best alternatives to " + product, List.of())));
        } else {
            warnings.add("Reddit and web search are off: TAVILY_API_KEY is missing.");
        }

        if (!youtubeKey.isBlank()) {
            jobs.add(task("YouTube", warnings, () -> youtube(product)));
        } else {
            warnings.add("YouTube is off: YOUTUBE_API_KEY is missing.");
        }

        List<Evidence> result = new ArrayList<>();
        Set<String> urls = new HashSet<>();
        for (var job : jobs) {
            for (Evidence e : job.join()) {
                if (!e.text().isBlank() && urls.add(e.url())) {
                    result.add(new Evidence(result.size() + 1, e.source(),
                            e.title(), e.url(), e.text()));
                }
            }
        }
        return new SourceResult(result, new ArrayList<>(warnings));
    }

    private CompletableFuture<List<Evidence>> task(
            String name, List<String> warnings, Callable<List<Evidence>> work) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return work.call();
            } catch (Exception e) {
                // Exception messages can contain API keys, so do not expose them.
                warnings.add(name + " could not be loaded.");
                return List.of();
            }
        });
    }

    private List<Evidence> search(String source, String query, List<String> domains) {
        Map<String, Object> body = new HashMap<>();
        body.put("query", query);
        body.put("max_results", 6);
        body.put("search_depth", "advanced");
        if (!domains.isEmpty()) body.put("include_domains", domains);

        JsonNode response = http.post()
                .uri("https://api.tavily.com/search")
                .header("Authorization", "Bearer " + tavilyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);

        List<Evidence> list = new ArrayList<>();
        if (response == null) return list;
        for (JsonNode r : response.path("results")) {
            list.add(new Evidence(0, source, r.path("title").asText(),
                    r.path("url").asText(), trim(r.path("content").asText(), 1800)));
        }
        return list;
    }

    private List<Evidence> youtube(String product) {
        JsonNode response = http.get()
                .uri("https://www.googleapis.com/youtube/v3/search"
                        + "?part=snippet&type=video&maxResults=4&q={q}&key={key}",
                        product + " review", youtubeKey)
                .retrieve()
                .body(JsonNode.class);

        List<Evidence> list = new ArrayList<>();
        if (response == null) return list;
        for (JsonNode item : response.path("items")) {
            String id = item.path("id").path("videoId").asText();
            if (id.isBlank()) continue;
            JsonNode snippet = item.path("snippet");
            String text = "Description: " + snippet.path("description").asText()
                    + "\nViewer comments:\n" + comments(id);
            list.add(new Evidence(0, "YouTube",
                    HtmlUtils.htmlUnescape(snippet.path("title").asText()),
                    "https://www.youtube.com/watch?v=" + id, trim(text, 3000)));
        }
        return list;
    }

    private String comments(String videoId) {
        try {
            JsonNode response = http.get()
                    .uri("https://www.googleapis.com/youtube/v3/commentThreads"
                            + "?part=snippet&videoId={id}&maxResults=15"
                            + "&order=relevance&textFormat=plainText&key={key}",
                            videoId, youtubeKey)
                    .retrieve()
                    .body(JsonNode.class);
            StringBuilder out = new StringBuilder();
            if (response != null) {
                for (JsonNode c : response.path("items")) {
                    out.append("- ").append(trim(c.at(
                            "/snippet/topLevelComment/snippet/textDisplay").asText(), 300))
                       .append('\n');
                }
            }
            return out.toString();
        } catch (Exception e) {
            return "Comments unavailable.";
        }
    }

    private static String trim(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
