package io.casehub.langchain4j.template;

import io.casehub.langchain4j.template.TemplateBinder.Binding;
import io.casehub.template.registry.TemplateMatch;
import io.casehub.template.registry.TemplateMatch.Matched;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Turns a model's natural-language answer into a typed record:
 * {@code Decision d = answers.bind("payments", answer, Decision.class)}.
 *
 * <p>After an AI service call guarded by {@link TemplateOutputGuardrail} for the same namespace and
 * type, {@code bind} on the returned text succeeds.
 */
public final class TemplateAnswers {

    private final TemplateExtractor extractor;
    private final Map<Class<?>, TemplateBinder<?>> binders = new ConcurrentHashMap<>();

    public TemplateAnswers(TemplateExtractor extractor) {
        this.extractor = Objects.requireNonNull(extractor, "extractor");
    }

    /** Extracts and binds; throws {@link TemplateExtractionException} when the text does not yield a {@code T}. */
    public <T> T bind(String namespace, String text, Class<T> type) {
        TemplateBinder<T> binder = binder(type);
        binder.validateAgainst(extractor.registry(), namespace);
        TemplateMatch match = extractor.extract(namespace, text, binder.templates());
        if (!(match instanceof Matched matched)) {
            throw new TemplateExtractionException("Answer does not match a template of '" + namespace + "'", match, null);
        }
        return switch (binder.bind(matched)) {
            case Binding.Bound<T> bound -> bound.value();
            case Binding.Failed<T> failed -> throw new TemplateExtractionException("Value '" + failed.failure().value()
                    + "' for " + failed.failure().field() + " is not a valid " + failed.failure().expectedType(),
                    match, failed.failure());
            case Binding.NotMapped<T> notMapped -> throw new TemplateExtractionException("Template '"
                    + matched.templateName() + "' is not mapped by " + type.getName(), match, null);
        };
    }

    /** Like {@link #bind}, but empty instead of throwing for an answer that does not yield a {@code T}. */
    public <T> Optional<T> tryBind(String namespace, String text, Class<T> type) {
        try {
            return Optional.of(bind(namespace, text, type));
        } catch (TemplateExtractionException e) {
            return Optional.empty();
        }
    }

    @SuppressWarnings("unchecked")
    public <T> TemplateBinder<T> binder(Class<T> type) {
        return (TemplateBinder<T>) binders.computeIfAbsent(type, TemplateBinder::of);
    }

    public TemplateExtractor extractor() {
        return extractor;
    }
}
