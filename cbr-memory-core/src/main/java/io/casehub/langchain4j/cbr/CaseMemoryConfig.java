package io.casehub.langchain4j.cbr;

import io.casehub.neocortex.memory.cbr.RetrievalMode;
import java.util.Map;
import java.util.Objects;

/**
 * Where and how {@link CaseMemory} stores and retrieves cases — the LangChain4j counterpart of
 * CaseHub engine's {@code CbrConfig}.
 *
 * @param domain neocortex memory domain (default {@code solution})
 * @param caseType the case type cases are stored and retrieved under
 * @param topK most cases one retrieval returns
 * @param minSimilarity cases scoring below are left out
 * @param weights per-feature weights (empty: equal)
 * @param retrievalMode {@code FEATURE_ONLY} (default) or {@code HYBRID} for stores that embed the problem text
 * @param vectorWeight weight of the problem-text similarity in {@code HYBRID}
 */
public record CaseMemoryConfig(
        String domain,
        String caseType,
        int topK,
        double minSimilarity,
        Map<String, Double> weights,
        RetrievalMode retrievalMode,
        double vectorWeight) {

    public static final String DEFAULT_DOMAIN = "solution";

    public CaseMemoryConfig {
        domain = domain == null || domain.isBlank() ? DEFAULT_DOMAIN : domain;
        if (caseType == null || caseType.isBlank()) {
            throw new IllegalArgumentException("A case type is required");
        }
        if (topK < 1) {
            throw new IllegalArgumentException("topK must be at least 1, got " + topK);
        }
        weights = weights == null ? Map.of() : Map.copyOf(weights);
        retrievalMode = Objects.requireNonNullElse(retrievalMode, RetrievalMode.FEATURE_ONLY);
    }

    /** Defaults: domain {@code solution}, top 3, no minimum, equal weights, feature-only, vector weight 0.5. */
    public static CaseMemoryConfig of(String caseType) {
        return new CaseMemoryConfig(DEFAULT_DOMAIN, caseType, 3, 0.0, Map.of(), RetrievalMode.FEATURE_ONLY, 0.5);
    }
}
