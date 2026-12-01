package io.casehub.langchain4j.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Keeps the agent simulation section of the consumer guide honest: capture once, replay offline. */
class SimulationExampleTest {

    @Test
    void captureThenReplay(@TempDir Path dir) throws Exception {
        List<String> answers = SimulationExample.captureThenReplay(dir);

        assertThat(answers).containsExactly(
                "The balance for account acc-100 is £3,245.00",
                "The balance for account acc-100 is £3,245.00");
    }
}
