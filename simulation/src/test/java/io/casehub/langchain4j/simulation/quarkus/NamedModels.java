package io.casehub.langchain4j.simulation.quarkus;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import io.quarkus.arc.properties.IfBuildProperty;
import io.smallrye.common.annotation.Identifier;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/** A qualified model, like one quarkus-langchain4j builds for {@code @ModelName("other")}. */
@ApplicationScoped
@IfBuildProperty(name = "casehub.test.named-model", stringValue = "true")
public class NamedModels {

    @Produces
    @ApplicationScoped
    @Identifier("other")
    ChatModel otherModel() {
        return new ChatModel() {
            @Override
            public ChatResponse doChat(ChatRequest request) {
                return ChatResponse.builder().aiMessage(AiMessage.from("real other")).build();
            }
        };
    }
}
