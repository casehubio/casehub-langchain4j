package io.casehub.langchain4j.template.quarkus;

import io.casehub.langchain4j.template.TemplateAnswers;
import io.casehub.langchain4j.template.quarkus.TestRecords.Approve;
import io.casehub.langchain4j.template.quarkus.TestRecords.Decision;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import io.casehub.template.registry.llm.AdaptiveTemplateRegistry;
import io.quarkus.arc.ClientProxy;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@QuarkusTest
@TestProfile(AdaptiveOnTest.Adaptive.class)
class AdaptiveOnTest {

    public static class Adaptive implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("casehub.langchain4j.template.adaptive.enabled", "true");
        }
    }

    @Inject
    UnifiedTemplateRegistry registry;
    @Inject
    TemplateAnswers answers;
    @Inject
    TestChatModel chatModel;

    @Test
    void adaptiveRegistry_classifiesNovelPhrasing() {
        assertThat(ClientProxy.unwrap(registry)).isInstanceOf(AdaptiveTemplateRegistry.class);
        assertThat(answers.bind("payments", TestRecords.NOVEL, Decision.class)).isInstanceOf(Approve.class);
        assertThat(chatModel.calls.get()).isPositive();
    }
}
