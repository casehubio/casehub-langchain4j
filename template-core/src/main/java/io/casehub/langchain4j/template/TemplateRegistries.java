package io.casehub.langchain4j.template;

import io.casehub.template.registry.CorpusLoader;
import io.casehub.template.registry.LanguageFamilyRegistry;
import io.casehub.template.registry.MatchingStrategy;
import io.casehub.template.registry.NlpTokenizerFactory;
import io.casehub.template.registry.TemplateNamespace;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import io.casehub.template.registry.nlp.CompositeNlpTokenizerFactory;
import io.casehub.template.registry.nlp.NlpTemplateRegistry;
import io.casehub.template.registry.nlp.svo.OpenNlpTokenizerFactory;
import io.casehub.template.registry.nlp.svo.SvoMatchingStrategy;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Builds platform template registries and loads corpus files into them, without CDI or Spring.
 *
 * <p>Corpus paths are {@code classpath:<resource>}, a corpus file or a directory of corpus files, in
 * platform's corpus format. A configured path that does not exist fails: a missing corpus would make
 * every extraction fail later, far from the cause.
 */
public final class TemplateRegistries {

    static final String CLASSPATH_PREFIX = "classpath:";

    private TemplateRegistries() {}

    /** platform's NLP registry (regex + lemma-based structural matching), English SVO strategy. */
    public static UnifiedTemplateRegistry nlp(double scoreThreshold) {
        NlpParts parts = NlpParts.create();
        return new NlpTemplateRegistry(parts.tokenizers(), parts.families(), parts.strategies(), scoreThreshold);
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
