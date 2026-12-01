package io.casehub.langchain4j.simulation.quarkus;

import static org.assertj.core.api.Assertions.assertThat;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.enterprise.inject.spi.BeanManager;
import jakarta.inject.Inject;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Replay replaces the default model only; qualified models still reach the real provider and are reported. */
@QuarkusTest
@TestProfile(ReplayNamedModelTest.Profile.class)
class ReplayNamedModelTest {

    public static class Profile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "casehub.langchain4j.simulation.mode", "replay",
                    "casehub.langchain4j.simulation.config", "classpath:simulation/test-simulation.yaml",
                    "casehub.test.named-model", "true");
        }
    }

    @Inject
    BeanManager beanManager;

    @Test
    void qualifiedModel_reportedAsNotReplaced() {
        assertThat(SimulationReplayBeans.unreplacedModels(beanManager))
                .singleElement().asString().contains("ChatModel").contains("other");
    }
}
