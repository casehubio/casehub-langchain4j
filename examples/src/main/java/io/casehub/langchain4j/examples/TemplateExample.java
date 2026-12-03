package io.casehub.langchain4j.examples;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;
import io.casehub.langchain4j.simulation.CapturingChatModelListener;
import io.casehub.langchain4j.simulation.ChatKeys;
import io.casehub.langchain4j.simulation.SimulatedChatModel;
import io.casehub.langchain4j.template.Template;
import io.casehub.langchain4j.template.TemplateAnswers;
import io.casehub.langchain4j.template.TemplateExtractor;
import io.casehub.langchain4j.template.TemplateOutputGuardrail;
import io.casehub.langchain4j.template.TemplateRegistries;
import io.casehub.langchain4j.template.TemplateSchemas;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * NLP templates: the model answers in prose, the application gets a typed record. The guardrail
 * reprompts when the answer does not have one of the expected forms; {@link TemplateAnswers} binds the
 * accepted answer. The model here is a replay of captured answers (agent simulation), so it runs offline.
 */
public final class TemplateExample {

    /** Either decision the payments corpus allows. */
    public sealed interface Decision permits Approve, Reject {}

    @Template("approve-transfer")
    public record Approve(BigDecimal amount, String account) implements Decision {}

    @Template("reject-transfer")
    public record Reject(String reason) implements Decision {}

    public record Result(Decision decision, int modelCalls) {}

    /** The AI service returns String: a record return type would switch LangChain4j to JSON mode. */
    interface Approver {
        @SystemMessage("You review payment transfers. {{forms}}")
        String review(@dev.langchain4j.service.V("forms") String forms,
                      @dev.langchain4j.service.UserMessage String request);
    }

    private TemplateExample() {}

    public static Result run(Path dir) throws IOException {
        UnifiedTemplateRegistry registry = TemplateRegistries.nlp(0.5);
        TemplateRegistries.register(registry,
                TemplateRegistries.readCorpus(List.of("classpath:corpus/payments.corpus.yaml")));
        TemplateAnswers answers = new TemplateAnswers(new TemplateExtractor(registry));
        TemplateSchemas schemas = new TemplateSchemas(registry);
        String request = "Transfer £20,000 to account GB82-WEST-1234 (daily limit £10,000).";

        // 1. Development: a stand-in "real" model answers; its answers are captured to a corpus file.
        Path captured = dir.resolve("captured.yaml");
        ChatModel real = new ReviewerModel(CapturingChatModelListener.toFile(captured.toString(), ChatKeys.conversation()));
        approver(real, answers, schemas).review(schemas.describe("payments"), request);

        // 2. Offline: the replayed model gives the same two answers; the guardrail reprompts once.
        Path config = dir.resolve("simulation.yaml");
        Files.writeString(config, """
                methods:
                  chat-model.chat:
                    strategy: key
                    corpus-files:
                      - %s
                """.formatted(captured));
        CountingModel replay = new CountingModel(SimulatedChatModel.builder().config(config.toString()).build());
        String answer = approver(replay, answers, schemas).review(schemas.describe("payments"), request);

        return new Result(answers.bind("payments", answer, Decision.class), replay.calls.get());
    }

    private static Approver approver(ChatModel model, TemplateAnswers answers, TemplateSchemas schemas) {
        return AiServices.builder(Approver.class)
                .chatModel(model)
                .outputGuardrails(new TemplateOutputGuardrail<>(answers, schemas, "payments", Decision.class))
                .build();
    }

    /** Stands in for a provider model: first a chatty answer off the expected forms, then a proper one. */
    static final class ReviewerModel implements ChatModel {

        private final ChatModelListener listener;

        ReviewerModel(ChatModelListener listener) {
            this.listener = listener;
        }

        @Override
        public List<ChatModelListener> listeners() {
            return List.of(listener);
        }

        @Override
        public ChatResponse doChat(ChatRequest request) {
            boolean reprompted = request.messages().stream()
                    .filter(UserMessage.class::isInstance)
                    .anyMatch(m -> ((UserMessage) m).singleText().contains("did not match any expected form"));
            String text = reprompted
                    ? "I reject the transfer because the limit is exceeded"
                    : "That is over the daily limit, so no.";
            return ChatResponse.builder().aiMessage(AiMessage.from(text)).build();
        }
    }

    /** Counts calls to the replayed model. */
    static final class CountingModel implements ChatModel {

        final AtomicInteger calls = new AtomicInteger();
        private final ChatModel delegate;

        CountingModel(ChatModel delegate) {
            this.delegate = delegate;
        }

        @Override
        public ChatResponse doChat(ChatRequest request) {
            calls.incrementAndGet();
            return delegate.chat(request);
        }
    }
}
