package io.casehub.langchain4j.template.quarkus;

import dev.langchain4j.model.chat.ChatModel;
import io.casehub.langchain4j.template.AdaptiveOptions;
import io.casehub.langchain4j.template.NlpComponents;
import io.casehub.langchain4j.template.TemplateRegistries;
import io.casehub.template.registry.LanguageFamilyRegistry;
import io.casehub.template.registry.MatchingStrategy;
import io.casehub.template.registry.MessageFormatResolver;
import io.casehub.template.registry.NlpTokenizerFactory;
import io.casehub.template.registry.TemplateNamespace;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import io.casehub.template.registry.llm.LlmVariationSeeder;
import io.casehub.template.registry.nlp.CompositeNlpTokenizerFactory;
import io.quarkus.arc.properties.IfBuildProperty;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
import jakarta.interceptor.Interceptor;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The opt-in adaptive tier ({@code casehub.langchain4j.template.adaptive.enabled=true}, build time):
 * replaces platform's registry with an {@code AdaptiveTemplateRegistry} classifying missed phrasings
 * with the application's default {@link ChatModel}, built from the same CDI parts as platform's registry
 * (tokenizers, strategies, language families, message-format resolver). platform's {@code CorpusRegistrar} still loads the
 * corpus into it; with {@code seed-variations=true} the corpus is then expanded once with seeded
 * paraphrases (one model call per pattern).
 */
@ApplicationScoped
@IfBuildProperty(name = TemplateConfig.ADAPTIVE_ENABLED, stringValue = "true")
public class AdaptiveTemplateBeans {

    /** Above platform's {@code @Default} producer; alternatives with higher priority win. */
    static final int PRIORITY = 500;
    /** After platform's {@code CorpusRegistrar} (default observer priority). */
    static final int SEED_OBSERVER_PRIORITY = Interceptor.Priority.APPLICATION + 1000;

    private static final Logger LOG = Logger.getLogger(AdaptiveTemplateBeans.class);

    @Produces
    @Alternative
    @Priority(PRIORITY)
    @ApplicationScoped
    UnifiedTemplateRegistry adaptiveTemplateRegistry(
            ChatModel chatModel,
            LanguageFamilyRegistry families,
            Instance<NlpTokenizerFactory> tokenizers,
            Instance<MatchingStrategy> strategies,
            Instance<MessageFormatResolver> resolver,
            @ConfigProperty(name = TemplateConfig.SCORE_THRESHOLD, defaultValue = "0.5") double scoreThreshold,
            @ConfigProperty(name = TemplateConfig.CONFIDENCE_THRESHOLD, defaultValue = "0.8") double confidence,
            @ConfigProperty(name = TemplateConfig.POSITIVE_TTL, defaultValue = "24h") Duration positiveTtl,
            @ConfigProperty(name = TemplateConfig.NEGATIVE_TTL, defaultValue = "1h") Duration negativeTtl,
            @ConfigProperty(name = TemplateConfig.MAX_ENTRIES, defaultValue = "10000") int maxEntries) {
        Map<String, MatchingStrategy> strategyMap = new LinkedHashMap<>();
        for (MatchingStrategy strategy : strategies) {
            strategyMap.put(strategy.familyId(), strategy);
        }
        // the same parts platform's TemplateRegistryBeans builds its registry from
        NlpComponents components = new NlpComponents(new CompositeNlpTokenizerFactory(tokenizers), families,
                strategyMap, resolver.isResolvable() ? resolver.get() : null);
        return TemplateRegistries.adaptive(scoreThreshold,
                new AdaptiveOptions(chatModel, confidence, positiveTtl, negativeTtl, maxEntries), components);
    }

    void seedVariations(@Observes @Priority(SEED_OBSERVER_PRIORITY) StartupEvent event,
                        UnifiedTemplateRegistry registry, ChatModel chatModel,
                        @ConfigProperty(name = TemplateConfig.SEED_VARIATIONS, defaultValue = "false") boolean seed,
                        @ConfigProperty(name = TemplateConfig.CORPUS_PATHS) Optional<String> corpusPaths) {
        if (!seed) {
            return;
        }
        LlmVariationSeeder seeder = new LlmVariationSeeder(chatModel);
        for (TemplateNamespace namespace : CorpusStartupCheck.check(corpusPaths)) {
            TemplateNamespace seeded = TemplateRegistries.seedVariations(registry, seeder, namespace);
            LOG.infof("Seeded template namespace '%s' with variations", seeded.name());
        }
    }
}
