package io.casehub.langchain4j.template;

import io.casehub.template.registry.UnifiedTemplateRegistry;

import java.util.List;

/** Shared fixtures: a real NLP registry loaded with the {@code payments} test corpus. */
final class TemplateTestSupport {

    static final String CORPUS = "classpath:corpus/payments.corpus.yaml";
    static final String APPROVE = "I approve the transfer of 5000 to account GB82-WEST-1234";
    static final String REJECT = "I reject the transfer because the limit is exceeded";

    private TemplateTestSupport() {}

    static UnifiedTemplateRegistry paymentsRegistry() {
        UnifiedTemplateRegistry registry = TemplateRegistries.nlp(0.5);
        TemplateRegistries.register(registry, TemplateRegistries.readCorpus(List.of(CORPUS)));
        return registry;
    }
}
