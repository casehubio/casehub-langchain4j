package io.casehub.langchain4j.cbr.quarkus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
@TestProfile(NoExtractorTest.Profile.class)
class NoExtractorTest {

    public static class Profile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("casehub.langchain4j.cbr.case-type", "support");
        }
    }

    @Inject
    CaseMemory memory;

    @Inject
    @Identifier("caseMemory")
    ContentRetriever caseRetriever;

    @Test
    void caseMemoryWorks_retrieverNamesMissingExtractor() {
        assertThat(memory.retain("p", "s", null, 0.5, Map.of("category", new FeatureValue.StringVal("x")))).isNotBlank();

        assertThatThrownBy(() -> caseRetriever.retrieve(Query.from("x")))
                .hasStackTraceContaining("CaseFeatureExtractor");
    }
}
