package io.casehub.langchain4j.cbr.spring;

import dev.langchain4j.rag.content.retriever.ContentRetriever;
import io.casehub.langchain4j.cbr.CaseFeatureExtractor;
import io.casehub.langchain4j.cbr.CaseMemory;
import io.casehub.langchain4j.cbr.CaseMemoryConfig;
import io.casehub.langchain4j.cbr.CaseMemoryContentRetriever;
import io.casehub.neocortex.memory.cbr.CbrRecordSchema;
import io.casehub.neocortex.memory.cbr.CbrRecordStore;
import io.casehub.neocortex.memory.cbr.RetrievalMode;
import io.casehub.platform.api.identity.CurrentPrincipal;
import java.time.Clock;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * {@link CaseMemory} over the application's neocortex {@link CbrRecordStore}, and — with a
 * {@link CaseFeatureExtractor} bean — a {@value #RETRIEVER_BEAN_NAME} {@link ContentRetriever} to add
 * to your augmentor or query router. Tracking skips that bean by name; tenancy keeps its contents
 * ({@code casehub_tenant_id}).
 */
@AutoConfiguration
@ConditionalOnClass({CbrRecordStore.class, ContentRetriever.class})
@ConditionalOnBean(CbrRecordStore.class)
public class CaseMemoryAutoConfiguration {

    public static final String RETRIEVER_BEAN_NAME = "caseMemoryRetriever";
    public static final String PREFIX = "casehub.langchain4j.cbr.";
    public static final String CASE_TYPE = PREFIX + "case-type";

    static final String DEFAULT_TENANT = "default";

    @Bean
    CaseMemory caseMemory(CbrRecordStore store, ObjectProvider<CbrRecordSchema> schema,
            ObjectProvider<CurrentPrincipal> principal, Environment environment) {
        String caseType = environment.getProperty(CASE_TYPE);
        if (caseType == null || caseType.isBlank()) {
            throw new IllegalStateException("casehub-langchain4j-cbr: set " + CASE_TYPE
                    + " — the case type cases are stored and retrieved under");
        }
        CaseMemoryConfig config = new CaseMemoryConfig(
                environment.getProperty(PREFIX + "domain", CaseMemoryConfig.DEFAULT_DOMAIN),
                caseType,
                environment.getProperty(PREFIX + "top-k", Integer.class, 3),
                environment.getProperty(PREFIX + "min-similarity", Double.class, 0.0),
                Map.of(),
                RetrievalMode.valueOf(environment.getProperty(PREFIX + "retrieval-mode", "FEATURE_ONLY").toUpperCase(Locale.ROOT)),
                environment.getProperty(PREFIX + "vector-weight", Double.class, 0.5));
        return new CaseMemory(store, config, schema.getIfAvailable(), () -> {
            CurrentPrincipal current = principal.getIfAvailable();
            return current == null ? DEFAULT_TENANT : current.tenancyId();
        }, Clock.systemUTC());
    }

    /** Not a default autowire candidate: inject it by name, it never displaces the application's retriever. */
    @Bean(name = RETRIEVER_BEAN_NAME, defaultCandidate = false)
    @ConditionalOnBean(CaseFeatureExtractor.class)
    ContentRetriever caseMemoryRetriever(CaseMemory memory, CaseFeatureExtractor extractor) {
        return new CaseMemoryContentRetriever(memory, extractor);
    }
}
