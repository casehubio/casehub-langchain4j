package io.casehub.langchain4j.template;

import io.casehub.template.registry.UnifiedTemplateRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NlpComponentsTest {

    private static final List<String> NOTICES = List.of("classpath:corpus/notices.corpus.yaml");

    @Test
    void withoutResolver_messageFormatCorpusRejected() {
        UnifiedTemplateRegistry registry = TemplateRegistries.nlp(0.5);
        assertThatThrownBy(() -> TemplateRegistries.register(registry, TemplateRegistries.readCorpus(NOTICES)))
                .hasMessageContaining("MessageFormatResolver");
    }

    @Test
    void nlp_withResolver_rendersMessageFormat() {
        UnifiedTemplateRegistry registry = TemplateRegistries.nlp(0.5,
                NlpComponents.defaults().withResolver(new PrefixingResolver()));
        TemplateRegistries.register(registry, TemplateRegistries.readCorpus(NOTICES));
        assertThat(new TemplateRenderer(registry).render("notices", "hold", Map.of("days", 3)))
                .isEqualTo("MF2 {days=3}");
    }

    @Test
    void adaptive_withResolver_rendersMessageFormat() {
        UnifiedTemplateRegistry registry = TemplateRegistries.adaptive(0.5,
                AdaptiveOptions.defaults(new ScriptedChatModel("{\"match\": false}")),
                NlpComponents.defaults().withResolver(new PrefixingResolver()));
        TemplateRegistries.register(registry, TemplateRegistries.readCorpus(NOTICES));
        assertThat(new TemplateRenderer(registry).render("notices", "hold", Map.of("days", 3)))
                .isEqualTo("MF2 {days=3}");
    }
}
