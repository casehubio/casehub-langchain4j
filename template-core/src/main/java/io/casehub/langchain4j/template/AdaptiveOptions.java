package io.casehub.langchain4j.template;

import dev.langchain4j.model.chat.ChatModel;

import java.time.Duration;
import java.util.Objects;

/**
 * Settings of the adaptive tier: the model that classifies phrasings the structural tiers miss, the
 * minimum confidence to accept its classification, and the classification cache.
 */
public record AdaptiveOptions(ChatModel chatModel, double confidenceThreshold, Duration positiveTtl,
                              Duration negativeTtl, int maxEntries) {

    public static final double DEFAULT_CONFIDENCE_THRESHOLD = 0.8;
    public static final Duration DEFAULT_POSITIVE_TTL = Duration.ofHours(24);
    public static final Duration DEFAULT_NEGATIVE_TTL = Duration.ofHours(1);
    public static final int DEFAULT_MAX_ENTRIES = 10_000;

    public AdaptiveOptions {
        Objects.requireNonNull(chatModel, "chatModel");
        if (!(confidenceThreshold > 0 && confidenceThreshold <= 1)) {
            throw new IllegalArgumentException("confidenceThreshold must be in (0, 1]: " + confidenceThreshold);
        }
        requirePositive(positiveTtl, "positiveTtl");
        requirePositive(negativeTtl, "negativeTtl");
        if (maxEntries <= 0) {
            throw new IllegalArgumentException("maxEntries must be positive: " + maxEntries);
        }
    }

    public static AdaptiveOptions defaults(ChatModel chatModel) {
        return new AdaptiveOptions(chatModel, DEFAULT_CONFIDENCE_THRESHOLD, DEFAULT_POSITIVE_TTL,
                DEFAULT_NEGATIVE_TTL, DEFAULT_MAX_ENTRIES);
    }

    private static void requirePositive(Duration duration, String name) {
        Objects.requireNonNull(duration, name);
        if (duration.isNegative() || duration.isZero()) {
            throw new IllegalArgumentException(name + " must be positive: " + duration);
        }
    }
}
