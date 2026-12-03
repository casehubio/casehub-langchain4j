package io.casehub.langchain4j.template;

import io.casehub.template.registry.CollisionDetector;
import io.casehub.template.registry.CorpusLoader;
import io.casehub.template.registry.LanguageFamilyRegistry;
import io.casehub.template.registry.MatchingStrategy;
import io.casehub.template.registry.NlpTokenizerFactory;
import io.casehub.template.registry.TemplateDefinition;
import io.casehub.template.registry.TemplateNamespace;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import io.casehub.template.registry.VariationSeeder;
import io.casehub.template.registry.llm.AdaptiveTemplateRegistry;
import io.casehub.template.registry.llm.ClassificationCache;
import io.casehub.template.registry.llm.LlmAdaptiveFallback;
import io.casehub.template.registry.nlp.CompositeNlpTokenizerFactory;
import io.casehub.template.registry.nlp.NlpTemplateRegistry;
import io.casehub.template.registry.nlp.svo.OpenNlpTokenizerFactory;
import io.casehub.template.registry.nlp.svo.SvoMatchingStrategy;
import org.jboss.logging.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Builds platform template registries and loads corpus files into them, without CDI or Spring.
 *
 * <p>Corpus paths are {@code classpath:<resource>}, a corpus file or a directory of corpus files, in
 * platform's corpus format. A configured path that does not exist fails: a missing corpus would make
 * every extraction fail later, far from the cause.
 */
public final class TemplateRegistries {

    static final String CLASSPATH_PREFIX = "classpath:";
    private static final Logger LOG = Logger.getLogger(TemplateRegistries.class);

    private TemplateRegistries() {}

    /** platform's NLP registry (regex + lemma-based structural matching), English SVO strategy. */
    public static UnifiedTemplateRegistry nlp(double scoreThreshold) {
        NlpParts parts = NlpParts.create();
        return new NlpTemplateRegistry(parts.tokenizers(), parts.families(), parts.strategies(), scoreThreshold);
    }

    /**
     * The adaptive registry: the NLP tiers first, then the model classifies phrasings they miss; accepted
     * classifications are cached and learned as variations. Calls the model; opt-in only.
     */
    public static UnifiedTemplateRegistry adaptive(double scoreThreshold, AdaptiveOptions options) {
        Objects.requireNonNull(options, "options");
        NlpParts parts = NlpParts.create();
        return new AdaptiveTemplateRegistry(parts.tokenizers(), parts.families(), parts.strategies(), scoreThreshold,
                new LlmAdaptiveFallback(options.chatModel()), options.confidenceThreshold(),
                new ClassificationCache(options.positiveTtl(), options.negativeTtl(), options.maxEntries()));
    }

    /**
     * Expands each template of a namespace with seeded variations (dropping those that collide with other
     * templates) and re-registers it with {@code replaceOrRegister}, so it works on a namespace that is
     * already loaded. Mirrors platform's {@code VariationSeedingService}, which uses {@code register}.
     * Re-registering resets that namespace's learned state, so call it at startup, after loading.
     */
    public static TemplateNamespace seedVariations(UnifiedTemplateRegistry registry, VariationSeeder seeder,
                                                   TemplateNamespace namespace) {
        Objects.requireNonNull(registry, "registry");
        Objects.requireNonNull(seeder, "seeder");
        Map<String, TemplateDefinition> expanded = new LinkedHashMap<>();
        for (TemplateDefinition definition : namespace.templates().values()) {
            List<String> variations = seeder.seed(definition, namespace.language());
            List<CollisionDetector.Collision> collisions = CollisionDetector.detect(variations,
                    definition.variables(), namespace.name(), definition.name(), registry);
            Set<String> colliding = collisions.stream().map(CollisionDetector.Collision::variation)
                    .collect(Collectors.toSet());
            for (CollisionDetector.Collision collision : collisions) {
                LOG.warnf("Variation '%s' for %s:%s collides with %s:%s; rejected", collision.variation(),
                        namespace.name(), definition.name(), collision.collidingNamespace(),
                        collision.collidingTemplate());
            }
            List<String> patterns = new ArrayList<>(definition.patterns());
            variations.stream().filter(v -> !colliding.contains(v) && !patterns.contains(v)).forEach(patterns::add);
            expanded.put(definition.name(), new TemplateDefinition(definition.name(), patterns,
                    definition.variables(), definition.messageFormat()));
        }
        TemplateNamespace result = new TemplateNamespace(namespace.name(), expanded, namespace.language());
        registry.replaceOrRegister(result);
        return result;
    }

    /** Reads the namespaces of every configured corpus path; blank entries are skipped. */
    public static List<TemplateNamespace> readCorpus(List<String> paths) {
        Objects.requireNonNull(paths, "paths");
        List<TemplateNamespace> namespaces = new ArrayList<>();
        for (String entry : paths) {
            String path = entry == null ? "" : entry.strip();
            if (path.isEmpty()) {
                continue;
            }
            if (path.startsWith(CLASSPATH_PREFIX)) {
                namespaces.add(readClasspath(path.substring(CLASSPATH_PREFIX.length())));
            } else {
                namespaces.addAll(readFilesystem(Path.of(path)));
            }
        }
        return namespaces;
    }

    /** Registers (or replaces) each namespace. */
    public static void register(UnifiedTemplateRegistry registry, List<TemplateNamespace> namespaces) {
        Objects.requireNonNull(registry, "registry");
        for (TemplateNamespace namespace : namespaces) {
            registry.replaceOrRegister(namespace);
        }
    }

    private static TemplateNamespace readClasspath(String resource) {
        String name = resource.startsWith("/") ? resource.substring(1) : resource;
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) {
            loader = TemplateRegistries.class.getClassLoader();
        }
        InputStream in = loader.getResourceAsStream(name);
        if (in == null) {
            throw new IllegalStateException("Template corpus classpath resource not found: " + resource);
        }
        try (in) {
            return CorpusLoader.loadNamespace(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read template corpus " + resource, e);
        }
    }

    private static List<TemplateNamespace> readFilesystem(Path path) {
        if (Files.isDirectory(path)) {
            return CorpusLoader.loadDirectory(path);
        }
        if (Files.isRegularFile(path)) {
            return List.of(CorpusLoader.loadNamespace(path));
        }
        throw new IllegalStateException("Template corpus path not found: " + path);
    }

    /** Tokenizers, language families and strategies, wired as platform's TemplateRegistryBeans does. */
    record NlpParts(NlpTokenizerFactory tokenizers, LanguageFamilyRegistry families,
                    Map<String, MatchingStrategy> strategies) {

        static NlpParts create() {
            NlpTokenizerFactory tokenizers = new CompositeNlpTokenizerFactory(List.of(new OpenNlpTokenizerFactory()));
            MatchingStrategy svo = new SvoMatchingStrategy();
            LanguageFamilyRegistry families = new LanguageFamilyRegistry();
            for (String language : tokenizers.supportedLanguages()) {
                families.register(language, svo.familyId());
            }
            return new NlpParts(tokenizers, families, Map.of(svo.familyId(), svo));
        }
    }
}
