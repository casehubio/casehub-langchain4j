package io.casehub.langchain4j.template;

import io.casehub.template.registry.TemplateMatch;
import io.casehub.template.registry.TemplateMatch.Matched;
import io.casehub.template.registry.TemplateNamespace;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import io.casehub.template.registry.VariationSeeder;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdaptiveRegistryTest {

    private static final String NOVEL = "Go ahead and send 5000 over to GB82";
    private static final String CLASSIFICATION = """
            {"match": true, "templateName": "approve-transfer", "fields": {"amount": "5000", "account": "GB82"},
             "suggestedVariation": "Go ahead and send ${amount} over to ${account}", "confidence": 0.95}""";

    private static List<TemplateNamespace> corpus() {
        return TemplateRegistries.readCorpus(List.of(TemplateTestSupport.CORPUS));
    }

    private static UnifiedTemplateRegistry adaptive(ScriptedChatModel model) {
        UnifiedTemplateRegistry registry = TemplateRegistries.adaptive(0.5, AdaptiveOptions.defaults(model));
        TemplateRegistries.register(registry, corpus());
        return registry;
    }

    @Test
    void novelPhrasing_classifiedByModel() {
        ScriptedChatModel model = new ScriptedChatModel(CLASSIFICATION);
        TemplateExtractor extractor = new TemplateExtractor(adaptive(model));

        TemplateMatch first = extractor.extract("payments", NOVEL);
        assertThat(first).isInstanceOf(Matched.class);
        assertThat(((Matched) first).templateName()).isEqualTo("approve-transfer");
        int callsAfterFirst = model.calls();
        assertThat(callsAfterFirst).isPositive();

        assertThat(extractor.extract("payments", NOVEL)).isInstanceOf(Matched.class);
        assertThat(model.calls()).isEqualTo(callsAfterFirst);
    }

    @Test
    void knownSentence_noModelCall() {
        ScriptedChatModel model = new ScriptedChatModel(CLASSIFICATION);
        assertThat(new TemplateExtractor(adaptive(model)).extract("payments", TemplateTestSupport.APPROVE))
                .isInstanceOf(Matched.class);
        assertThat(model.calls()).isZero();
    }

    @Test
    void nlpRegistry_neverCallsModel() {
        assertThat(new TemplateExtractor(TemplateTestSupport.paymentsRegistry()).extract("payments", NOVEL))
                .isNotInstanceOf(Matched.class);
    }

    @Test
    void seedVariations_addsPatterns_replacesLoaded() {
        UnifiedTemplateRegistry registry = TemplateTestSupport.paymentsRegistry();
        VariationSeeder seeder = (template, language) -> template.name().equals("approve-transfer")
                ? List.of("I okay the transfer of ${amount} to account ${account}")
                : List.of();
        TemplateNamespace payments = corpus().get(0);

        TemplateNamespace seeded = TemplateRegistries.seedVariations(registry, seeder, payments);

        assertThat(seeded.templates().get("approve-transfer").patterns()).hasSize(2);
        TemplateMatch match = new TemplateExtractor(registry).extract("payments", "I okay the transfer of 10 to account X");
        assertThat(match).isInstanceOf(Matched.class);
        assertThat(((Matched) match).templateName()).isEqualTo("approve-transfer");
    }

    @Test
    void options_validate() {
        ScriptedChatModel model = new ScriptedChatModel("x");
        assertThatThrownBy(() -> new AdaptiveOptions(model, 0, Duration.ofHours(1), Duration.ofHours(1), 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AdaptiveOptions(model, 0.8, Duration.ofHours(1), Duration.ofHours(1), 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(AdaptiveOptions.defaults(model).confidenceThreshold()).isEqualTo(0.8);
        assertThat(AdaptiveOptions.defaults(model).positiveTtl()).isEqualTo(Duration.ofHours(24));
        assertThat(AdaptiveOptions.defaults(model).negativeTtl()).isEqualTo(Duration.ofHours(1));
        assertThat(AdaptiveOptions.defaults(model).maxEntries()).isEqualTo(10_000);
    }
}
