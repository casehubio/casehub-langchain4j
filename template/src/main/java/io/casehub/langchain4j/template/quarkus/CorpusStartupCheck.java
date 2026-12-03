package io.casehub.langchain4j.template.quarkus;

import io.casehub.langchain4j.template.TemplateRegistries;
import io.casehub.template.registry.TemplateNamespace;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Fails startup when a configured corpus path does not exist (platform's registrar only warns, and a
 * missing corpus would make every extraction fail), and warns once when none is configured.
 */
@ApplicationScoped
public class CorpusStartupCheck {

    private static final Logger LOG = Logger.getLogger(CorpusStartupCheck.class);

    @ConfigProperty(name = TemplateConfig.CORPUS_PATHS)
    Optional<String> corpusPaths;

    void onStartup(@Observes StartupEvent event) {
        if (check(corpusPaths).isEmpty()) {
            LOG.warnf("No template corpus configured (%s); template extraction has no namespaces",
                    TemplateConfig.CORPUS_PATHS);
        }
    }

    /** Reads every configured entry; throws {@link IllegalStateException} naming a missing one. */
    static List<TemplateNamespace> check(Optional<String> paths) {
        if (paths.isEmpty() || paths.get().isBlank()) {
            return List.of();
        }
        return TemplateRegistries.readCorpus(Arrays.asList(paths.get().split(",")));
    }
}
