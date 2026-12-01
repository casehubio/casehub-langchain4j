package io.casehub.langchain4j.simulation.quarkus;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
import java.util.List;

/** The application's "real" model: answers "real: <question>", with every listener bean attached. */
@ApplicationScoped
public class AppModels {

    @Produces
    @ApplicationScoped
    ChatModel appChatModel(@Any Instance<ChatModelListener> listeners) {
        List<ChatModelListener> attached = listeners.stream().toList();
        return new ChatModel() {
            @Override
            public ChatResponse doChat(ChatRequest request) {
                String question = ((UserMessage) request.messages().get(request.messages().size() - 1)).singleText();
                return ChatResponse.builder().aiMessage(AiMessage.from("real: " + question)).build();
            }

            @Override
            public List<ChatModelListener> listeners() {
                return attached;
            }
        };
    }

    static ChatRequest ask(String text) {
        return ChatRequest.builder().messages(UserMessage.from(text)).build();
    }
}
