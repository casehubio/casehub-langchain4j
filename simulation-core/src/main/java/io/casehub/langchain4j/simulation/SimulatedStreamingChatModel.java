package io.casehub.langchain4j.simulation;

import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import java.util.List;

/**
 * A {@link StreamingChatModel} that answers from a simulation corpus: the whole text as one partial
 * response, then the complete response. A miss reaches {@code onError} as
 * {@link ChatSimulationMissException}.
 */
public class SimulatedStreamingChatModel implements StreamingChatModel {

    private final ChatResolver resolver;
    private final ChatSimulation simulation;
    private final List<ChatModelListener> listeners;

    private SimulatedStreamingChatModel(Builder builder) {
        this.simulation = builder.simulation();
        this.resolver = new ChatResolver(simulation);
        this.listeners = builder.listeners;
    }

    public static Builder builder() {
        return new Builder();
    }

    public ChatSimulation simulation() {
        return simulation;
    }

    @Override
    public void doChat(ChatRequest request, StreamingChatResponseHandler handler) {
        ChatResponse response;
        try {
            response = resolver.resolve(request);
        } catch (RuntimeException e) {
            handler.onError(e);
            return;
        }
        String text = response.aiMessage().text();
        if (text != null && !text.isEmpty()) {
            handler.onPartialResponse(text);
        }
        handler.onCompleteResponse(response);
    }

    @Override
    public List<ChatModelListener> listeners() {
        return listeners;
    }

    public static final class Builder extends ChatResolver.Builder<Builder> {

        private Builder() {}

        public SimulatedStreamingChatModel build() {
            return new SimulatedStreamingChatModel(this);
        }
    }
}
