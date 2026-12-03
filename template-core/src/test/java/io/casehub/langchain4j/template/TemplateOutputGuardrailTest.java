package io.casehub.langchain4j.template;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.guardrail.OutputGuardrailException;
import dev.langchain4j.guardrail.config.OutputGuardrailsConfig;
import dev.langchain4j.service.AiServices;
import io.casehub.langchain4j.template.TestTypes.Approve;
import io.casehub.langchain4j.template.TestTypes.Decision;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TemplateOutputGuardrailTest {

    interface Assistant {
        String decide(String request);
    }

    private final UnifiedTemplateRegistry registry = TemplateTestSupport.paymentsRegistry();
    private final TemplateAnswers answers = new TemplateAnswers(new TemplateExtractor(registry));
    private final TemplateSchemas schemas = new TemplateSchemas(registry);

    @Test
    void matching_passesThroughProse() {
        String polite = "Sure! " + TemplateTestSupport.APPROVE + ". Anything else?";
        ScriptedChatModel model = new ScriptedChatModel(polite);
        String answer = assistant(model, Decision.class).decide("Transfer 5000 to GB82-WEST-1234?");
        assertThat(answer).isEqualTo(polite);
        assertThat(answers.bind("payments", answer, Decision.class)).isInstanceOf(Approve.class);
        assertThat(model.calls()).isEqualTo(1);
    }

    @Test
    void offForm_repromptsWithSchema_thenPasses() {
        ScriptedChatModel model = new ScriptedChatModel("Fine, go ahead.", TemplateTestSupport.REJECT);
        assertThat(assistant(model, Decision.class).decide("Transfer?")).isEqualTo(TemplateTestSupport.REJECT);
        assertThat(lastUserMessage(model, 1))
                .contains("did not match any expected form")
                .contains("I reject the transfer because ${reason}");
    }

    @Test
    void bindingFailure_repromptsNamingField() {
        ScriptedChatModel model = new ScriptedChatModel("I approve the transfer of 5k to account GB82",
                TemplateTestSupport.APPROVE);
        assistant(model, Decision.class).decide("Transfer?");
        assertThat(lastUserMessage(model, 1)).contains("'5k' for amount is not a valid BigDecimal");
    }

    @Test
    void unmappedTemplate_reprompts_withMappedFormsOnly() {
        ScriptedChatModel model = new ScriptedChatModel(TemplateTestSupport.REJECT, TemplateTestSupport.APPROVE);
        assertThat(assistant(model, Approve.class).decide("Transfer?")).isEqualTo(TemplateTestSupport.APPROVE);
        String reprompt = lastUserMessage(model, 1);
        assertThat(reprompt).contains("I approve the transfer of ${amount}");
        assertThat(reprompt.substring(reprompt.indexOf(TemplateSchemas.HEADER))).doesNotContain("I reject");
    }

    @Test
    void neverMatches_failsAfterRetries() {
        ScriptedChatModel model = new ScriptedChatModel("Fine, go ahead.");
        assertThatThrownBy(() -> assistant(model, Decision.class).decide("Transfer?"))
                .isInstanceOf(OutputGuardrailException.class);
        // LangChain4j counts maxRetries as total model calls for one invocation
        assertThat(model.calls()).isEqualTo(OutputGuardrailsConfig.MAX_RETRIES_DEFAULT);
    }

    @Test
    void badRecordType_failsOnFirstCall_notReprompt() {
        ScriptedChatModel model = new ScriptedChatModel(TemplateTestSupport.APPROVE);
        assertThatThrownBy(() -> assistant(model, TestTypes.Wrong.class).decide("Transfer?"))
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .rootCause().hasMessageContaining("account");
        assertThat(model.calls()).isEqualTo(1);
    }

    private <T> Assistant assistant(ScriptedChatModel model, Class<T> type) {
        return AiServices.builder(Assistant.class)
                .chatModel(model)
                .outputGuardrails(new TemplateOutputGuardrail<>(answers, schemas, "payments", type))
                .build();
    }

    private static String lastUserMessage(ScriptedChatModel model, int requestIndex) {
        List<ChatMessage> messages = model.requests().get(requestIndex).messages();
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i) instanceof UserMessage user) {
                return user.singleText();
            }
        }
        throw new AssertionError("no user message");
    }
}
