package io.casehub.langchain4j.template.spring;

import dev.langchain4j.model.chat.ChatModel;
import io.casehub.langchain4j.template.AdaptiveOptions;
import io.casehub.langchain4j.template.NlpComponents;
import io.casehub.langchain4j.template.TemplateAnswers;
import io.casehub.langchain4j.template.TemplateExtractor;
import io.casehub.langchain4j.template.TemplateRegistries;
import io.casehub.langchain4j.template.TemplateRenderer;
import io.casehub.langchain4j.template.TemplateSchemas;
import io.casehub.template.registry.MessageFormatResolver;
import io.casehub.template.registry.TemplateNamespace;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import io.casehub.template.registry.llm.LlmVariationSeeder;
import org.jboss.logging.Logger;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * NLP templates for Spring Boot: builds platform's template registry (or, with
 * {@code casehub.langchain4j.template.adaptive.enabled=true}, the adaptive one using a {@link ChatModel}
 * bean; a {@code MessageFormatResolver} bean, e.g. platform's mf2 one, renders {@code message-format}
 * templates), loads {@code casehub.langchain4j.template.corpus-paths}, and exposes the extractor, answers,
 * renderer and schema text. Every bean backs off to an application bean of the same type. Nothing is
 * attached to AI services.
 */
@AutoConfiguration
@ConditionalOnClass(UnifiedTemplateRegistry.class)
public class TemplateAutoConfiguration {

    static final String PREFIX = "casehub.langchain4j.template.";
    static final String CORPUS_PATHS = PREFIX + "corpus-paths";
    static final String SCORE_THRESHOLD = PREFIX + "score-threshold";
    static final String ADAPTIVE_ENABLED = PREFIX + "adaptive.enabled";
    static final String CHAT_MODEL = PREFIX + "adaptive.chat-model";
    static final String CONFIDENCE_THRESHOLD = PREFIX + "adaptive.confidence-threshold";
    static final String SEED_VARIATIONS = PREFIX + "adaptive.seed-variations";
    static final String POSITIVE_TTL = PREFIX + "adaptive.cache.positive-ttl";
    static final String NEGATIVE_TTL = PREFIX + "adaptive.cache.negative-ttl";
    static final String MAX_ENTRIES = PREFIX + "adaptive.cache.max-entries";

    private static final Logger LOG = Logger.getLogger(TemplateAutoConfiguration.class);

    @Bean
    @ConditionalOnMissingBean
    public UnifiedTemplateRegistry casehubTemplateRegistry(Environment environment, ListableBeanFactory beans,
                                                           ObjectProvider<MessageFormatResolver> resolver) {
        NlpComponents components = NlpComponents.defaults().withResolver(resolver.getIfUnique());
        double scoreThreshold = environment.getProperty(SCORE_THRESHOLD, Double.class, 0.5);
        boolean adaptive = environment.getProperty(ADAPTIVE_ENABLED, Boolean.class, false);
        ChatModel model = adaptive ? chatModel(environment, beans) : null;
        UnifiedTemplateRegistry registry = adaptive
                ? TemplateRegistries.adaptive(scoreThreshold, new AdaptiveOptions(model,
                        environment.getProperty(CONFIDENCE_THRESHOLD, Double.class, AdaptiveOptions.DEFAULT_CONFIDENCE_THRESHOLD),
                        environment.getProperty(POSITIVE_TTL, Duration.class, AdaptiveOptions.DEFAULT_POSITIVE_TTL),
                        environment.getProperty(NEGATIVE_TTL, Duration.class, AdaptiveOptions.DEFAULT_NEGATIVE_TTL),
                        environment.getProperty(MAX_ENTRIES, Integer.class, AdaptiveOptions.DEFAULT_MAX_ENTRIES)),
                        components)
                : TemplateRegistries.nlp(scoreThreshold, components);

        String paths = environment.getProperty(CORPUS_PATHS, "");
        List<TemplateNamespace> namespaces = TemplateRegistries.readCorpus(Arrays.asList(paths.split(",")));
        if (namespaces.isEmpty()) {
            LOG.warnf("No template corpus configured (%s); template extraction has no namespaces", CORPUS_PATHS);
        }
        TemplateRegistries.register(registry, namespaces);
        if (adaptive && environment.getProperty(SEED_VARIATIONS, Boolean.class, false)) {
            LlmVariationSeeder seeder = new LlmVariationSeeder(model);
            namespaces.forEach(namespace -> TemplateRegistries.seedVariations(registry, seeder, namespace));
        }
        return registry;
    }

    @Bean
    @ConditionalOnMissingBean
    public TemplateExtractor templateExtractor(UnifiedTemplateRegistry registry) {
        return new TemplateExtractor(registry);
    }

    @Bean
    @ConditionalOnMissingBean
    public TemplateAnswers templateAnswers(TemplateExtractor extractor) {
        return new TemplateAnswers(extractor);
    }

    @Bean
    @ConditionalOnMissingBean
    public TemplateRenderer templateRenderer(UnifiedTemplateRegistry registry) {
        return new TemplateRenderer(registry);
    }

    @Bean
    @ConditionalOnMissingBean
    public TemplateSchemas templateSchemas(UnifiedTemplateRegistry registry) {
        return new TemplateSchemas(registry);
    }

    /** The bean named by {@code adaptive.chat-model}, else the only {@link ChatModel} bean. */
    private static ChatModel chatModel(Environment environment, ListableBeanFactory beans) {
        String name = environment.getProperty(CHAT_MODEL);
        if (name != null && !name.isBlank()) {
            if (!beans.containsBean(name)) {
                throw new IllegalStateException("No ChatModel bean named '" + name + "' (" + CHAT_MODEL + ")");
            }
            return beans.getBean(name, ChatModel.class);
        }
        Map<String, ChatModel> models = beans.getBeansOfType(ChatModel.class);
        if (models.size() != 1) {
            throw new IllegalStateException("The adaptive template tier needs one ChatModel bean, found "
                    + models.keySet() + "; set " + CHAT_MODEL);
        }
        return models.values().iterator().next();
    }
}
