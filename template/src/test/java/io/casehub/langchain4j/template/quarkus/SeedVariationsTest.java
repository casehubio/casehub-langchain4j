package io.casehub.langchain4j.template.quarkus;

import io.casehub.langchain4j.template.TemplateAnswers;
import io.casehub.langchain4j.template.quarkus.TestRecords.Approve;
import io.casehub.langchain4j.template.quarkus.TestRecords.Decision;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@QuarkusTest
@TestProfile(SeedVariationsTest.Seeding.class)
class SeedVariationsTest {

    public static class Seeding implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("casehub.langchain4j.template.adaptive.enabled", "true",
                    "casehub.langchain4j.template.adaptive.seed-variations", "true");
        }
    }

    @Inject
    TemplateAnswers answers;
    @Inject
    TestChatModel chatModel;

    @Test
    void seededVariation_matchesWithoutClassification() {
        int afterStartup = chatModel.calls.get();
        assertThat(afterStartup).isPositive();
        assertThat(answers.bind("payments", TestRecords.SEEDED, Decision.class))
                .isEqualTo(new Approve(new BigDecimal("10"), "X"));
        assertThat(chatModel.calls.get()).isEqualTo(afterStartup);
    }
}
