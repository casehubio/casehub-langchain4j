package io.casehub.langchain4j.template.quarkus;

/** Configuration keys read by the Quarkus wiring. */
final class TemplateConfig {

    /** platform's key, read by its {@code CorpusRegistrar}; checked here at startup. */
    static final String CORPUS_PATHS = "casehub.template.corpus-paths";
    /** platform's key for the registry's score threshold. */
    static final String SCORE_THRESHOLD = "casehub.template.score-threshold";

    static final String ADAPTIVE_ENABLED = "casehub.langchain4j.template.adaptive.enabled";
    static final String CONFIDENCE_THRESHOLD = "casehub.langchain4j.template.adaptive.confidence-threshold";
    static final String SEED_VARIATIONS = "casehub.langchain4j.template.adaptive.seed-variations";
    static final String POSITIVE_TTL = "casehub.langchain4j.template.adaptive.cache.positive-ttl";
    static final String NEGATIVE_TTL = "casehub.langchain4j.template.adaptive.cache.negative-ttl";
    static final String MAX_ENTRIES = "casehub.langchain4j.template.adaptive.cache.max-entries";

    private TemplateConfig() {}
}
