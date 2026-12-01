package io.casehub.langchain4j.simulation;

import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import io.casehub.platform.simulation.KeyExtractor;
import io.casehub.platform.simulation.SimulationKeyNotFoundException;
import io.casehub.platform.simulation.SimulationNoMatchException;
import io.casehub.platform.simulation.SimulationStrategy;
import java.util.Map;
import java.util.Optional;

/** Resolves a request against a {@link ChatSimulation}; shared by the simulated models. */
final class ChatResolver {

    private final ChatSimulation simulation;

    ChatResolver(ChatSimulation simulation) {
        this.simulation = simulation;
    }

    ChatResponse resolve(ChatRequest request) {
        ChatSimulationInput input = ChatSimulationCodec.input(request);
        Optional<SimulationStrategy<Object, Object>> strategy =
                simulation.runtime().strategyFor(ChatSimulation.METHOD);
        if (strategy.isEmpty()) {
            throw miss(input, null);
        }
        Object output;
        try {
            output = strategy.get().resolve(input);
        } catch (SimulationKeyNotFoundException | SimulationNoMatchException e) {
            throw miss(input, e);
        }
        if (output == null) {
            throw miss(input, null);
        }
        ChatSimulationOutput typed = output instanceof ChatSimulationOutput o
                ? o
                : ChatSimulationCodec.outputFromMap((Map<?, ?>) output);
        return ChatSimulationCodec.response(typed);
    }

    private ChatSimulationMissException miss(ChatSimulationInput input, Throwable cause) {
        KeyExtractor<Object> keys = simulation.keys();
        String key;
        try {
            key = keys.extract(input);
        } catch (RuntimeException e) {
            key = "<no key: " + e.getMessage() + ">";
        }
        return new ChatSimulationMissException(ChatSimulation.METHOD, key, keys.toString(), cause);
    }

    /** Builder state shared by the two models. */
    abstract static class Builder<B extends Builder<B>> {

        String config;
        ChatSimulation simulation;
        KeyExtractor<Object> keys = ChatKeys.conversation();
        java.util.List<dev.langchain4j.model.chat.listener.ChatModelListener> listeners = java.util.List.of();

        /** A platform {@code simulation.yaml} location. */
        public B config(String location) {
            this.config = location;
            return self();
        }

        /** A simulation to share (takes precedence over {@link #config(String)}). */
        public B simulation(ChatSimulation simulation) {
            this.simulation = simulation;
            return self();
        }

        /** The key extractor used when loading {@link #config(String)}; default {@link ChatKeys#conversation()}. */
        public B keyExtractor(KeyExtractor<Object> keys) {
            this.keys = keys;
            return self();
        }

        public B listeners(java.util.List<dev.langchain4j.model.chat.listener.ChatModelListener> listeners) {
            this.listeners = java.util.List.copyOf(listeners);
            return self();
        }

        ChatSimulation simulation() {
            if (simulation != null) {
                return simulation;
            }
            if (config == null) {
                throw new IllegalStateException("A simulated model needs config(location) or simulation(ChatSimulation)");
            }
            return ChatSimulation.load(config, keys);
        }

        @SuppressWarnings("unchecked")
        private B self() {
            return (B) this;
        }
    }
}
