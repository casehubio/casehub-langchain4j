package io.casehub.langchain4j.simulation.quarkus;

import static org.assertj.core.api.Assertions.assertThat;

import dev.langchain4j.model.chat.ChatModel;
import io.casehub.langchain4j.simulation.ChatSimulation;
import io.casehub.platform.simulation.SimulationOverlay;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import java.util.Map;
import org.junit.jupiter.api.Test;

@QuarkusTest
@TestProfile(ReplayModeTest.Profile.class)
class ReplayModeTest {

    public static class Profile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "casehub.langchain4j.simulation.mode", "replay",
                    "casehub.langchain4j.simulation.config", "classpath:simulation/test-simulation.yaml");
        }
    }

    @Inject
    ChatModel model;

    @Inject
    ChatSimulation simulation;

    @Test
    void defaultChatModel_isSimulated() {
        assertThat(model.chat(AppModels.ask("What is the balance for account acc-100?")).aiMessage().text())
                .isEqualTo("The balance for account acc-100 is £3,245.00");
    }

    @Test
    void simulationBean_pushProfile() {
        SimulationOverlay overlay = simulation.pushProfile("alt");
        try {
            assertThat(model.chat(AppModels.ask("Is the branch open today?")).aiMessage().text())
                    .isEqualTo("Yes, until 17:00.");
        } finally {
            simulation.popOverlay(overlay);
        }
    }
}
