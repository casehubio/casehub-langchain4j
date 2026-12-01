package io.casehub.langchain4j.simulation.quarkus;

import static org.assertj.core.api.Assertions.assertThat;

import dev.langchain4j.model.chat.ChatModel;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;

@QuarkusTest
@TestProfile(CaptureModeTest.Profile.class)
class CaptureModeTest {

    static final Path FILE = Path.of("target", "capture-mode-test.yaml").toAbsolutePath();

    public static class Profile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "casehub.langchain4j.simulation.mode", "capture",
                    "casehub.langchain4j.simulation.capture-file", "file:" + FILE);
        }
    }

    @Inject
    ChatModel model;

    @Test
    void listenerWritesFile() throws Exception {
        assertThat(model.chat(AppModels.ask("captured question")).aiMessage().text())
                .isEqualTo("real: captured question");

        assertThat(Files.readString(FILE)).contains("captured question").contains("real: captured question");
    }
}
