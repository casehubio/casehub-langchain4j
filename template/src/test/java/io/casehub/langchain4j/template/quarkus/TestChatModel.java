package io.casehub.langchain4j.template.quarkus;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import jakarta.inject.Singleton;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * The application's (only, default) chat model in tests: answers platform's classification and
 * seeding prompts, and counts calls.
 */
@Singleton
public class TestChatModel implements ChatModel {

    static final String CLASSIFICATION = """
            {"match": true, "templateName": "approve-transfer", "fields": {"amount": "5000", "account": "GB82"},
             "suggestedVariation": "Go ahead and send ${amount} over to ${account}", "confidence": 0.95}""";

    final AtomicInteger calls = new AtomicInteger();

    @Override
    public ChatResponse doChat(ChatRequest request) {
        calls.incrementAndGet();
        String system = request.messages().stream().filter(SystemMessage.class::isInstance)
                .map(m -> ((SystemMessage) m).text()).findFirst().orElse("");
        String text;
        if (system.startsWith("You classify")) {
            text = CLASSIFICATION;
        } else if (system.startsWith("You generate semantic paraphrases")) {
            text = lastText(request).contains("I approve the transfer")
                    ? "[\"I okay the transfer of ${amount} to account ${account}\"]"
                    : "[]";
        } else {
            text = "unexpected";
        }
        return ChatResponse.builder().aiMessage(AiMessage.from(text)).build();
    }

    private static String lastText(ChatRequest request) {
        ChatMessage last = request.messages().get(request.messages().size() - 1);
        return last.toString();
    }
}
