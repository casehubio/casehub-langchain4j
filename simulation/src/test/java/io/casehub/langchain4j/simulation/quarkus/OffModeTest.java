package io.casehub.langchain4j.simulation.quarkus;

import static org.assertj.core.api.Assertions.assertThat;

import dev.langchain4j.model.chat.ChatModel;
import io.casehub.langchain4j.simulation.ChatSimulation;
import io.casehub.langchain4j.simulation.CapturingChatModelListener;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

@QuarkusTest
class OffModeTest {

    @Inject
    ChatModel model;

    @Inject
    Instance<ChatSimulation> simulations;

    @Inject
    Instance<CapturingChatModelListener> captures;

    @Test
    void appModelUntouched() {
        assertThat(model.chat(AppModels.ask("anything")).aiMessage().text()).isEqualTo("real: anything");
        assertThat(simulations.isResolvable()).isFalse();
        assertThat(captures.isResolvable()).isFalse();
    }
}
