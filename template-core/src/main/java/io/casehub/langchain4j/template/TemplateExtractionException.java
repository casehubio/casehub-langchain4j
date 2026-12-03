package io.casehub.langchain4j.template;

import io.casehub.template.registry.TemplateMatch;

import java.util.Objects;
import java.util.Optional;

/** The text did not yield the requested record: no match, a near miss, an unmapped template, or a bad value. */
public class TemplateExtractionException extends RuntimeException {

    private final transient TemplateMatch match;
    private final transient BindingFailure failure;

    public TemplateExtractionException(String message, TemplateMatch match, BindingFailure failure) {
        super(message);
        this.match = Objects.requireNonNull(match, "match");
        this.failure = failure;
    }

    public TemplateMatch match() {
        return match;
    }

    public Optional<BindingFailure> failure() {
        return Optional.ofNullable(failure);
    }
}
