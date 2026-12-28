package com.reviewlens;
import org.springframework.web.client.RestClientResponseException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reviewlens.Models.*;
import jakarta.validation.Valid;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ReviewController {
    private final SourceService sources;
    private final AiService ai;
    private final ObjectMapper mapper;

    public ReviewController(SourceService sources, AiService ai, ObjectMapper mapper) {
        this.sources = sources;
        this.ai = ai;
        this.mapper = mapper;
    }

    @PostMapping("/analyze")
    public AnalyzeResponse analyze(@Valid @RequestBody AnalyzeRequest request) throws Exception {
        if (!ai.configured() || !sources.configured()) {
            try (var in = new ClassPathResource("demo.json").getInputStream()) {
                return new AnalyzeResponse(true, mapper.readTree(in), List.of(),
                        List.of("Demo mode: this is fictional data, not a review of your product."));
            }
        }

        SourceResult found = sources.collect(request.product());
        if (found.evidence().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "No reviews found. Check your API keys or try a more exact product name.");
        }

        try {
    return new AnalyzeResponse(false, ai.analyze(request, found.evidence()),
            found.evidence(), found.warnings());
} catch (RestClientResponseException e) {
    System.err.println("GEMINI ERROR " + e.getStatusCode() + ": " + e.getResponseBodyAsString());
    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
            "Gemini returned error " + e.getStatusCode().value() + ". See the terminal for details.");
} catch (Exception e) {
    e.printStackTrace();
    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
            "AI analysis failed: " + e.getClass().getSimpleName() + ". See the terminal for details.");
}
    }
}
