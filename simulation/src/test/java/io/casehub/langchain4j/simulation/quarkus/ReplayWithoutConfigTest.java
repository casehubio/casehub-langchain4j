package io.casehub.langchain4j.simulation.quarkus;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class ReplayWithoutConfigTest {

    @Test
    void replayWithoutConfig_failsStartup() {
        assertThatThrownBy(() -> SimulationReplayBeans.load(Optional.empty(), "conversation"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("casehub.langchain4j.simulation.config");
    }

    @Test
    void captureWithoutFile_fails() {
        assertThatThrownBy(() -> SimulationCaptureBeans.listener(Optional.empty(), "conversation"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("casehub.langchain4j.simulation.capture-file");
    }
}
