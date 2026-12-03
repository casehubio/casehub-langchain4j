package io.casehub.langchain4j.template.spring;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import io.casehub.langchain4j.template.Template;
import io.casehub.langchain4j.template.TemplateAnswers;
import io.casehub.langchain4j.template.TemplateExtractor;
import io.casehub.langchain4j.template.TemplateRegistries;
import io.casehub.langchain4j.template.TemplateRenderer;
import io.casehub.langchain4j.template.TemplateSchemas;
import io.casehub.template.registry.MessageFormatResolver;
import io.casehub.template.registry.MessageFormatSchema;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import io.casehub.template.registry.llm.AdaptiveTemplateRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class TemplateAutoConfigurationTest {

    static final String APPROVE = "I approve the transfer of 5000 to account GB82-WEST-1234";
    static final String NOVEL = "Go ahead and send 5000 over to GB82";
    static final String CLASSIFICATION = """
            {"match": true, "templateName": "approve-transfer", "fields": {"amount": "5000", "account": "GB82"},
             "suggestedVariation": "Go ahead and send ${amount} over to ${account}", "confidence": 0.95}""";
    static final String CORPUS = "casehub.langchain4j.template.corpus-paths=classpath:corpus/payments.corpus.yaml";

    @Template("approve-transfer")
    record Approve(BigDecimal amount, String account) {}

    static final class CountingModel implements ChatModel {
        final AtomicInteger calls = new AtomicInteger();

        @Override
        public ChatResponse doChat(ChatRequest request) {
            calls.incrementAndGet();
            return ChatResponse.builder().aiMessage(AiMessage.from(CLASSIFICATION)).build();
        }
    }

    static final class ThrowingModel implements ChatModel {
        @Override
        public ChatResponse doChat(ChatRequest request) {
            throw new AssertionError("chat model must not be called");
        }
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(TemplateAutoConfiguration.class));

    @Test
    void corpus_registersBeans_bindWorks() {
        runner.withPropertyValues(CORPUS).run(context -> {
            assertThat(context).hasSingleBean(TemplateExtractor.class).hasSingleBean(TemplateRenderer.class)
                    .hasSingleBean(TemplateSchemas.class).hasSingleBean(UnifiedTemplateRegistry.class);
            assertThat(context.getBean(TemplateAnswers.class).bind("payments", APPROVE, Approve.class))
                    .isEqualTo(new Approve(new BigDecimal("5000"), "GB82-WEST-1234"));
        });
    }

    @Test
    void noCorpus_startsWithBeans() {
        runner.run(context -> assertThat(context).hasNotFailed().hasSingleBean(TemplateAnswers.class));
    }

    @Test
    void missingCorpus_failsContext() {
        runner.withPropertyValues("casehub.langchain4j.template.corpus-paths=classpath:corpus/nope.yaml")
                .run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining("corpus/nope.yaml"));
    }

    @Test
    void adaptive_usesNamedModel() {
        CountingModel classifier = new CountingModel();
        CountingModel other = new CountingModel();
        runner.withPropertyValues(CORPUS, "casehub.langchain4j.template.adaptive.enabled=true",
                        "casehub.langchain4j.template.adaptive.chat-model=classifier")
                .withBean("classifier", ChatModel.class, () -> classifier)
                .withBean("other", ChatModel.class, () -> other)
                .run(context -> {
                    assertThat(context.getBean(UnifiedTemplateRegistry.class)).isInstanceOf(AdaptiveTemplateRegistry.class);
                    assertThat(context.getBean(TemplateAnswers.class).bind("payments", NOVEL, Approve.class))
                            .isEqualTo(new Approve(new BigDecimal("5000"), "GB82"));
                    assertThat(classifier.calls.get()).isPositive();
                    assertThat(other.calls.get()).isZero();
                });
    }

    @Test
    void adaptive_ambiguousModel_fails() {
        runner.withPropertyValues(CORPUS, "casehub.langchain4j.template.adaptive.enabled=true")
                .withBean("a", ChatModel.class, CountingModel::new)
                .withBean("b", ChatModel.class, CountingModel::new)
                .run(context -> assertThat(context).getFailure().rootCause()
                        .hasMessageContaining("casehub.langchain4j.template.adaptive.chat-model"));
    }

    @Test
    void adaptiveOff_neverTouchesChatModel() {
        runner.withPropertyValues(CORPUS).withBean(ChatModel.class, ThrowingModel::new).run(context -> {
            assertThat(context.getBean(UnifiedTemplateRegistry.class)).isNotInstanceOf(AdaptiveTemplateRegistry.class);
            assertThat(context.getBean(TemplateAnswers.class).tryBind("payments", NOVEL, Approve.class)).isEmpty();
        });
    }

    static final class PrefixingResolver implements MessageFormatResolver {
        record Compiled(String pattern) implements CompiledMessage {}

        @Override
        public CompiledMessage compile(String pattern, String languageTag) {
            return new Compiled(pattern);
        }

        @Override
        public String format(CompiledMessage compiledMessage, Map<String, String> values) {
            return "MF2 " + new TreeMap<>(values);
        }

        @Override
        public MessageFormatSchema extractSchema(String pattern) {
            return new MessageFormatSchema(pattern, null, null);
        }
    }

    static final String WITH_NOTICES = "casehub.langchain4j.template.corpus-paths="
            + "classpath:corpus/payments.corpus.yaml,classpath:corpus/notices.corpus.yaml";

    @Test
    void messageFormatResolverBean_used() {
        runner.withPropertyValues(WITH_NOTICES).withBean(MessageFormatResolver.class, PrefixingResolver::new)
                .run(context -> assertThat(context.getBean(TemplateRenderer.class)
                        .render("notices", "hold", Map.of("days", 3))).isEqualTo("MF2 {days=3}"));
    }

    @Test
    void messageFormatResolverBean_usedByAdaptive() {
        runner.withPropertyValues(WITH_NOTICES, "casehub.langchain4j.template.adaptive.enabled=true")
                .withBean(MessageFormatResolver.class, PrefixingResolver::new)
                .withBean(ChatModel.class, CountingModel::new)
                .run(context -> assertThat(context.getBean(TemplateRenderer.class)
                        .render("notices", "hold", Map.of("days", 3))).isEqualTo("MF2 {days=3}"));
    }

    @Test
    void userRegistry_backsOff() {
        UnifiedTemplateRegistry own = TemplateRegistries.nlp(0.5);
        TemplateRegistries.register(own, TemplateRegistries.readCorpus(List.of("classpath:corpus/payments.corpus.yaml")));
        runner.withBean(UnifiedTemplateRegistry.class, () -> own).run(context -> {
            assertThat(context.getBean(UnifiedTemplateRegistry.class)).isSameAs(own);
            assertThat(context.getBean(TemplateExtractor.class).registry()).isSameAs(own);
        });
    }
}
