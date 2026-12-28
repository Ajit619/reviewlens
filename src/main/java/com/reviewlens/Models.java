package com.reviewlens;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class Models {
    private Models() {}

    public record AnalyzeRequest(
            @NotBlank @Size(max = 120) String product,
            @Size(max = 60) String budget,
            @Size(max = 300) String needs) {}

    public record Evidence(int id, String source, String title, String url, String text) {}

    public record SourceResult(List<Evidence> evidence, List<String> warnings) {}

    public record AnalyzeResponse(boolean demo, JsonNode report,
                                  List<Evidence> evidence, List<String> warnings) {}
}
