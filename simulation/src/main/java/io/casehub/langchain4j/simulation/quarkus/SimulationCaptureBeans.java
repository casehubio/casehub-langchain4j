package io.casehub.langchain4j.simulation.quarkus;

import io.casehub.langchain4j.simulation.CapturingChatModelListener;
import io.casehub.langchain4j.simulation.ChatKeys;
import io.casehub.langchain4j.simulation.SimulationProperties;
import io.quarkus.arc.properties.IfBuildProperty;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import java.util.Optional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Capture: a {@code ChatModelListener} bean that quarkus-langchain4j attaches to every model it builds.
 * Present only in builds where {@value SimulationProperties#MODE} is {@code capture}.
 */
@ApplicationScoped
@IfBuildProperty(name = SimulationProperties.MODE, stringValue = "capture")
public class SimulationCaptureBeans {

    @Produces
    @ApplicationScoped
    CapturingChatModelListener capturingListener(
            @ConfigProperty(name = SimulationProperties.CAPTURE_FILE) Optional<String> file,
            @ConfigProperty(name = SimulationProperties.KEY, defaultValue = "conversation") String key) {
        return listener(file, key);
    }

    static CapturingChatModelListener listener(Optional<String> file, String key) {
        String location = file.filter(f -> !f.isBlank()).orElseThrow(() -> new IllegalStateException(
                "casehub.langchain4j.simulation.mode=capture needs " + SimulationProperties.CAPTURE_FILE
                        + " — the corpus file to write"));
        return CapturingChatModelListener.toFile(location, ChatKeys.named(key));
    }
}
