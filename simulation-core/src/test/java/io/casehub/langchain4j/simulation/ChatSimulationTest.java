package io.casehub.langchain4j.simulation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.casehub.langchain4j.simulation.ChatSimulationInput.Message;
import io.casehub.platform.simulation.KeyExtractor;
import io.casehub.platform.simulation.SimulationOverlay;
import io.casehub.platform.simulation.SimulationStrategy;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChatSimulationTest {

    static final String CONFIG = "classpath:simulation/test-simulation.yaml";

    static ChatSimulationInput question(String text) {
        return new ChatSimulationInput(List.of(new Message("USER", text, null, null, null)), null);
    }

    static Object answer(ChatSimulation simulation, ChatSimulationInput input) {
        SimulationStrategy<Object, Object> strategy =
                simulation.runtime().<Object, Object>strategyFor(ChatSimulation.METHOD).orElseThrow();
        return strategy.resolve(input);
    }

    static String text(Object output) {
        return ChatSimulationCodec.outputFromMap((Map<?, ?>) output).text();
    }

    @Test
    void load_keysRecordsWithoutKey() {
        ChatSimulation simulation = ChatSimulation.load(CONFIG, ChatKeys.conversation());

        assertThat(text(answer(simulation, question("What is the balance for account acc-100?"))))
                .isEqualTo("The balance for account acc-100 is £3,245.00");
    }

    @Test
    void load_keepsExplicitKey() {
        KeyExtractor<Object> lastUser = ChatKeys.lastUserMessage();
        ChatSimulation simulation = ChatSimulation.load(CONFIG, lastUser);

        assertThat(text(answer(simulation, question("hello")))).isEqualTo("Hello! How can I help?");
        assertThat(simulation.keys()).isSameAs(lastUser);
    }

    @Test
    void pushProfile_addsAnswers_popRestores() {
        ChatSimulation simulation = ChatSimulation.load(CONFIG, ChatKeys.conversation());

        SimulationOverlay overlay = simulation.pushProfile("alt");
        assertThat(text(answer(simulation, question("Is the branch open today?")))).isEqualTo("Yes, until 17:00.");

        simulation.popOverlay(overlay);
        assertThatThrownBy(() -> answer(simulation, question("Is the branch open today?")))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void pushProfile_unknown_rejected() {
        ChatSimulation simulation = ChatSimulation.load(CONFIG, ChatKeys.conversation());

        assertThatThrownBy(() -> simulation.pushProfile("nope"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nope");
    }

    @Test
    void load_fileAndPlainPaths(@TempDir Path dir) throws Exception {
        Path config = dir.resolve("simulation.yaml");
        try (InputStream in = SimulationPaths.open(CONFIG)) {
            Files.copy(in, config);
        }

        for (String location : List.of("file:" + config, config.toString())) {
            ChatSimulation simulation = ChatSimulation.load(location, ChatKeys.conversation());
            assertThat(text(answer(simulation, question("What is the balance for account acc-100?"))))
                    .startsWith("The balance");
        }
    }

    @Test
    void load_missingLocation_namesIt() {
        assertThatThrownBy(() -> ChatSimulation.load("classpath:simulation/absent.yaml", ChatKeys.conversation()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("simulation/absent.yaml");
        assertThatThrownBy(() -> ChatSimulation.load("/no/such/simulation.yaml", ChatKeys.conversation()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("/no/such/simulation.yaml");
    }
}
