package io.casehub.langchain4j.cbr.quarkus;

import dev.langchain4j.rag.content.retriever.ContentRetriever;
import io.casehub.langchain4j.cbr.CaseFeatureExtractor;
import io.casehub.langchain4j.cbr.CaseMemory;
import io.casehub.langchain4j.cbr.CaseMemoryConfig;
import io.casehub.langchain4j.cbr.CaseMemoryContentRetriever;
import io.casehub.neocortex.memory.cbr.CbrRecordSchema;
import io.casehub.neocortex.memory.cbr.CbrRecordStore;
import io.casehub.neocortex.memory.cbr.RetrievalMode;
import io.casehub.platform.api.identity.CurrentPrincipal;
import io.quarkus.arc.InjectableBean;
import io.quarkus.runtime.StartupEvent;
import io.smallrye.common.annotation.Identifier;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
import java.time.Clock;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

/**
 * {@link CaseMemory} and a {@code @Identifier("caseMemory")} {@link ContentRetriever} over the
 * application's neocortex {@link CbrRecordStore}. The retriever is qualified so it never becomes the
 * default retriever: add it to your augmentor or query router yourself.
 *
 * <p>The beans are always declared but stay inert without a real store (neocortex's no-op store is a
 * default bean and does not count): the application starts unchanged, and using them fails naming the
 * missing {@code CbrRecordStore} (or {@code CaseFeatureExtractor} for the retriever).
 */
@ApplicationScoped
public class CaseMemoryBeans {

    public static final String PREFIX = "casehub.langchain4j.cbr.";
    public static final String CASE_TYPE = PREFIX + "case-type";
    public static final String RETRIEVER = "caseMemory";

    static final String DEFAULT_TENANT = "default";

    private static final Logger LOG = Logger.getLogger(CaseMemoryBeans.class);

    @Produces
    @ApplicationScoped
    CaseMemory caseMemory(Instance<CbrRecordStore> stores, Instance<CbrRecordSchema> schemas,
            Instance<CurrentPrincipal> principals,
            @ConfigProperty(name = CASE_TYPE) Optional<String> caseType,
            @ConfigProperty(name = PREFIX + "domain", defaultValue = CaseMemoryConfig.DEFAULT_DOMAIN) String domain,
            @ConfigProperty(name = PREFIX + "top-k", defaultValue = "3") int topK,
            @ConfigProperty(name = PREFIX + "min-similarity", defaultValue = "0.0") double minSimilarity,
            @ConfigProperty(name = PREFIX + "retrieval-mode", defaultValue = "FEATURE_ONLY") String retrievalMode,
            @ConfigProperty(name = PREFIX + "vector-weight", defaultValue = "0.5") double vectorWeight) {
        if (!hasRealStore(stores)) {
            throw new IllegalStateException("casehub-langchain4j-cbr: no CbrRecordStore bean — add a neocortex store"
                    + " (memory-cbr-inmem, memory-cbr-jpa, memory-qdrant) or your own");
        }
        CaseMemoryConfig config = new CaseMemoryConfig(domain, caseType(caseType), topK, minSimilarity, Map.of(),
                RetrievalMode.valueOf(retrievalMode.toUpperCase(Locale.ROOT)), vectorWeight);
        return new CaseMemory(stores.get(), config, schemas.isResolvable() ? schemas.get() : null, tenant(principals),
                Clock.systemUTC());
    }

    @Produces
    @ApplicationScoped
    @Identifier(RETRIEVER)
    ContentRetriever caseMemoryRetriever(CaseMemory memory, Instance<CaseFeatureExtractor> extractors) {
        if (!extractors.isResolvable()) {
            throw new IllegalStateException("casehub-langchain4j-cbr: the case-memory retriever needs a"
                    + " CaseFeatureExtractor bean — the features to compare cases on");
        }
        return new CaseMemoryContentRetriever(memory, extractors.get());
    }

    /** With a real store, check the configuration at startup instead of at the first question. */
    void validate(@Observes StartupEvent event, Instance<CbrRecordStore> stores, Instance<CaseMemory> memory,
            Instance<CaseFeatureExtractor> extractors) {
        if (!hasRealStore(stores)) {
            return;
        }
        memory.get().config();
        if (!extractors.isResolvable()) {
            LOG.info("casehub-langchain4j-cbr: no CaseFeatureExtractor bean — CaseMemory works, the case-memory"
                    + " retriever does not");
        }
    }

    static boolean hasRealStore(Instance<CbrRecordStore> stores) {
        if (!stores.isResolvable()) {
            return false;
        }
        return !(stores.getHandle().getBean() instanceof InjectableBean<?> bean && bean.isDefaultBean());
    }

    static String caseType(Optional<String> caseType) {
        return caseType.filter(t -> !t.isBlank()).orElseThrow(() -> new IllegalStateException(
                "casehub-langchain4j-cbr: set " + CASE_TYPE + " — the case type cases are stored and retrieved under"));
    }

    private static Supplier<String> tenant(Instance<CurrentPrincipal> principals) {
        if (!principals.isResolvable()) {
            return () -> DEFAULT_TENANT;
        }
        CurrentPrincipal principal = principals.get();
        return principal::tenancyId;
    }
}
