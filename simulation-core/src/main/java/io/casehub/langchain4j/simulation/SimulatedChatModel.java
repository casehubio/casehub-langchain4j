package io.casehub.langchain4j.simulation;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import java.util.List;

/**
 * A {@link ChatModel} that answers from a simulation corpus ({@value ChatSimulation#METHOD}). A request
 * the corpus cannot answer throws {@link ChatSimulationMissException}; no real model is ever called.
 */
public class SimulatedChatModel implements ChatModel {

    private final ChatResolver resolver;
    private final ChatSimulation simulation;
    private final List<ChatModelListener> listeners;

    private SimulatedChatModel(Builder builder) {
        this.simulation = builder.simulation();
        this.resolver = new ChatResolver(simulation);
        this.listeners = builder.listeners;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** The simulation this model answers from. */
    public ChatSimulation simulation() {
        return simulation;
    }

    @Override
    public ChatResponse doChat(ChatRequest request) {
        return resolver.resolve(request);
    }

    @Override
    public List<ChatModelListener> listeners() {
        return listeners;
    }

    public static final class Builder extends ChatResolver.Builder<Builder> {

        private Builder() {}

        public SimulatedChatModel build() {
            return new SimulatedChatModel(this);
        }
    }
}
