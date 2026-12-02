package io.casehub.langchain4j.cbr.quarkus;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.casehub.langchain4j.cbr.CaseMemory;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Only a default-bean store (like neocortex's no-op one) and no case type: the app starts. */
@QuarkusTest
@TestProfile(DefaultBeanStoreTest.Profile.class)
class DefaultBeanStoreTest {

    public static class Profile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "casehub.test.cbr.default-store", "true",
                    "quarkus.arc.exclude-types", "io.casehub.neocortex.memory.cbr.inmem.InMemoryCbrRecordStore");
        }
    }

    @Inject
    CaseMemory memory;

    @Test
    void defaultBeanStoreOnly_startsWithoutCaseMemory() {
        assertThatThrownBy(() -> memory.similar(null, Map.of()))
                .hasStackTraceContaining("CbrRecordStore");
    }
}
