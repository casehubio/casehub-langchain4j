package io.casehub.langchain4j.cbr.quarkus;

import static org.assertj.core.api.Assertions.assertThat;

import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.query.Query;
import io.casehub.langchain4j.cbr.CaseMemory;
import io.casehub.neocortex.memory.cbr.FeatureValue;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.smallrye.common.annotation.Identifier;
import jakarta.inject.Inject;
import java.util.Map;
import org.junit.jupiter.api.Test;

@QuarkusTest
@TestProfile(CaseMemoryWiringTest.Profile.class)
class CaseMemoryWiringTest {

    public static class Profile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("casehub.langchain4j.cbr.case-type", "support", "casehub.test.cbr.extractor", "true");
        }
    }

    @Inject
    CaseMemory memory;

    @Inject
    @Identifier("caseMemory")
    ContentRetriever caseRetriever;

    @Inject
    ContentRetriever appRetriever;

    @Test
    void retainedCase_retrievedThroughQualifiedRetriever() {
        memory.retain("card declined", "retry with 3DS", "resolved", 0.8,
                Map.of("category", new FeatureValue.StringVal("payments")));

        assertThat(caseRetriever.retrieve(Query.from("payments: my card fails")))
                .singleElement().satisfies(c -> assertThat(c.textSegment().text()).contains("retry with 3DS"));
        assertThat(memory.config().caseType()).isEqualTo("support");
    }

    @Test
    void defaultRetriever_staysTheApplications() {
        assertThat(appRetriever.retrieve(Query.from("x")).get(0).textSegment().text()).isEqualTo("app document");
    }
}
