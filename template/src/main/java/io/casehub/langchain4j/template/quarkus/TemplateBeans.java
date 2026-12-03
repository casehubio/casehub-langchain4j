package io.casehub.langchain4j.template.quarkus;

import io.casehub.langchain4j.template.TemplateAnswers;
import io.casehub.langchain4j.template.TemplateExtractor;
import io.casehub.langchain4j.template.TemplateRenderer;
import io.casehub.langchain4j.template.TemplateSchemas;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/**
 * Template beans over platform's {@link UnifiedTemplateRegistry} (produced by platform's
 * {@code TemplateRegistryBeans}, loaded from {@code casehub.template.corpus-paths} by its
 * {@code CorpusRegistrar}). Nothing is attached to AI services: guardrails and schema text are the
 * developer's to add.
 */
@ApplicationScoped
public class TemplateBeans {

    @Produces
    @ApplicationScoped
    TemplateExtractor templateExtractor(UnifiedTemplateRegistry registry) {
        return new TemplateExtractor(registry);
    }

    @Produces
    @ApplicationScoped
    TemplateAnswers templateAnswers(TemplateExtractor extractor) {
        return new TemplateAnswers(extractor);
    }

    @Produces
    @ApplicationScoped
    TemplateRenderer templateRenderer(UnifiedTemplateRegistry registry) {
        return new TemplateRenderer(registry);
    }

    @Produces
    @ApplicationScoped
    TemplateSchemas templateSchemas(UnifiedTemplateRegistry registry) {
        return new TemplateSchemas(registry);
    }
}
