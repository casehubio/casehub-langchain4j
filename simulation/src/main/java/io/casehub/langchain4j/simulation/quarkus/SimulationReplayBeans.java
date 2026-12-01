package io.casehub.langchain4j.simulation.quarkus;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import io.casehub.langchain4j.simulation.ChatKeys;
import io.casehub.langchain4j.simulation.SimulationProperties;
import io.casehub.langchain4j.simulation.ChatSimulation;
import io.casehub.langchain4j.simulation.SimulatedChatModel;
import io.casehub.langchain4j.simulation.SimulatedStreamingChatModel;
import io.quarkus.arc.properties.IfBuildProperty;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Default;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.spi.Bean;
import jakarta.enterprise.inject.spi.BeanManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

/**
 * Replay: the default {@link ChatModel} and {@link StreamingChatModel} answer from the simulation
 * corpus. Present only in builds where {@value SimulationProperties#MODE} is {@code replay} (a
 * build-time property in Quarkus). Models selected by name ({@code @ModelName}) are not replaced.
 */
@ApplicationScoped
@IfBuildProperty(name = SimulationProperties.MODE, stringValue = "replay")
public class SimulationReplayBeans {

    /** Above the other casehub-langchain4j alternatives; application alternatives should stay below 100. */
    public static final int PRIORITY = 500;

    private static final Logger LOG = Logger.getLogger(SimulationReplayBeans.class);

    @Produces
    @ApplicationScoped
    ChatSimulation chatSimulation(
            @ConfigProperty(name = SimulationProperties.CONFIG) Optional<String> config,
            @ConfigProperty(name = SimulationProperties.KEY, defaultValue = "conversation") String key) {
        return load(config, key);
    }

    @Produces
    @Alternative
    @Priority(PRIORITY)
    @ApplicationScoped
    ChatModel simulatedChatModel(ChatSimulation simulation, @Any Instance<ChatModelListener> listeners) {
        return SimulatedChatModel.builder().simulation(simulation).listeners(list(listeners)).build();
    }

    @Produces
    @Alternative
    @Priority(PRIORITY)
    @ApplicationScoped
    StreamingChatModel simulatedStreamingChatModel(ChatSimulation simulation, @Any Instance<ChatModelListener> listeners) {
        return SimulatedStreamingChatModel.builder().simulation(simulation).listeners(list(listeners)).build();
    }

    /**
     * Loads the corpus at startup, so a missing or broken config fails the application, not the first
     * call, and warns about models replay does not replace.
     */
    void loadAtStartup(@Observes StartupEvent event, ChatSimulation simulation, BeanManager beanManager) {
        simulation.keys();
        List<String> unreplaced = unreplacedModels(beanManager);
        if (!unreplaced.isEmpty()) {
            LOG.warnf("casehub-langchain4j-simulation replay replaces the default ChatModel and StreamingChatModel only;"
                    + " these models still call the real provider: %s", unreplaced);
        }
    }

    /** Qualified chat model beans (e.g. {@code @ModelName}) that replay leaves in place. */
    static List<String> unreplacedModels(BeanManager beanManager) {
        List<String> found = new ArrayList<>();
        for (Class<?> type : List.of(ChatModel.class, StreamingChatModel.class)) {
            for (Bean<?> bean : beanManager.getBeans(type, Any.Literal.INSTANCE)) {
                boolean isDefault = bean.getQualifiers().stream().anyMatch(Default.class::isInstance);
                if (!isDefault && bean.getBeanClass() != SimulationReplayBeans.class) {
                    found.add(type.getSimpleName() + " " + bean.getQualifiers().stream()
                            .filter(q -> !(q instanceof Any))
                            .map(Object::toString)
                            .toList());
                }
            }
        }
        return found;
    }

    static ChatSimulation load(Optional<String> config, String key) {
        String location = config.filter(c -> !c.isBlank()).orElseThrow(() -> new IllegalStateException(
                "casehub.langchain4j.simulation.mode=replay needs " + SimulationProperties.CONFIG
                        + " — the platform simulation.yaml to answer from"));
        return ChatSimulation.load(location, ChatKeys.named(key));
    }

    private static List<ChatModelListener> list(Instance<ChatModelListener> listeners) {
        return listeners.stream().toList();
    }
}
