package io.casehub.langchain4j.template.quarkus;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.service.AiServices;
import io.casehub.langchain4j.template.TemplateAnswers;
import io.casehub.langchain4j.template.TemplateOutputGuardrail;
import io.casehub.langchain4j.template.TemplateRenderer;
import io.casehub.langchain4j.template.TemplateSchemas;
import io.casehub.langchain4j.template.quarkus.TestRecords.Approve;
import io.casehub.langchain4j.template.quarkus.TestRecords.Decision;
import io.casehub.langchain4j.template.quarkus.TestRecords.Reject;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import io.casehub.template.registry.llm.AdaptiveTemplateRegistry;
import io.casehub.template.registry.nlp.NlpTemplateRegistry;
import io.quarkus.arc.ClientProxy;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@QuarkusTest
class TemplateWiringTest {

    interface Assistant {
        String decide(String request);
    }

    @Inject
    UnifiedTemplateRegistry registry;
    @Inject
    TemplateAnswers answers;
    @Inject
    TemplateRenderer renderer;
    @Inject
    TemplateSchemas schemas;
    @Inject
    TestChatModel chatModel;

    @Test
    void beansBindAndRender() {
        assertThat(answers.bind("payments", TestRecords.APPROVE, Decision.class))
                .isEqualTo(new Approve(new BigDecimal("5000"), "GB82-WEST-1234"));
        assertThat(renderer.render("payments", new Reject("x"))).startsWith("I reject the transfer");
        assertThat(schemas.describe("payments")).contains("${reason}");
    }

    @Test
    void guardrailRepromptsThenPasses() {
        Deque<String> script = new ArrayDeque<>(List.of("Fine, go ahead.", TestRecords.REJECT));
        ChatModel model = new ChatModel() {
            @Override
            public ChatResponse doChat(ChatRequest request) {
                return ChatResponse.builder().aiMessage(AiMessage.from(script.poll())).build();
            }
        };
        Assistant assistant = AiServices.builder(Assistant.class).chatModel(model)
                .outputGuardrails(new TemplateOutputGuardrail<>(answers, schemas, "payments", Decision.class))
                .build();
        String answer = assistant.decide("Transfer?");
        assertThat(answers.bind("payments", answer, Decision.class)).isEqualTo(new Reject("the limit is exceeded"));
    }

    @Test
    void adaptiveOff_usesPlatformRegistry() {
        assertThat(ClientProxy.unwrap(registry)).isInstanceOf(NlpTemplateRegistry.class).isNotInstanceOf(AdaptiveTemplateRegistry.class);
        answers.tryBind("payments", TestRecords.NOVEL, Decision.class);
        assertThat(chatModel.calls.get()).isZero();
    }
}
