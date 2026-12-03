package io.casehub.langchain4j.template;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.guardrail.OutputGuardrailException;
import dev.langchain4j.guardrail.OutputGuardrailResult;
import dev.langchain4j.guardrail.config.OutputGuardrailsConfig;
import dev.langchain4j.service.AiServices;
import io.casehub.langchain4j.template.TestTypes.Approve;
import io.casehub.langchain4j.template.TestTypes.Decision;
import io.casehub.template.registry.TemplateMatch.NearMiss;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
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
    void nearMissOfUnmappedTemplate_repromptsWithMappedFormsOnly() {
        String answer = "I sort of reject it";
        UnifiedTemplateRegistry nearMissing = (UnifiedTemplateRegistry) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {UnifiedTemplateRegistry.class}, (proxy, method, args) -> {
                    if (method.getName().equals("match") && args != null && args.length == 2 && answer.equals(args[1])) {
                        return new NearMiss("payments", answer, "reject-transfer", "I reject the transfer because ${reason}");
                    }
                    try {
                        return method.invoke(registry, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
        TemplateOutputGuardrail<Approve> guardrail = new TemplateOutputGuardrail<>(
                new TemplateAnswers(new TemplateExtractor(nearMissing)), new TemplateSchemas(nearMissing),
                "payments", Approve.class);

        OutputGuardrailResult result = guardrail.validate(AiMessage.from(answer));

        assertThat(result.isReprompt()).isTrue();
        assertThat(result.getReprompt()).hasValueSatisfying(text -> assertThat(text)
                .contains("I approve the transfer of ${amount}")
                .doesNotContain("I reject the transfer"));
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
