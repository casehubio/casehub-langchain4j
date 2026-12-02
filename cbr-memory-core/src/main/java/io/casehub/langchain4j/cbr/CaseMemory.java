package io.casehub.langchain4j.cbr;

import io.casehub.neocortex.cognitive.Confidence;
import io.casehub.neocortex.cognitive.ConfidenceOrigin;
import io.casehub.neocortex.memory.MemoryDomain;
import io.casehub.neocortex.memory.cbr.CbrFeatureRecord;
import io.casehub.neocortex.memory.cbr.CbrMatch;
import io.casehub.neocortex.memory.cbr.CbrOutcome;
import io.casehub.neocortex.memory.cbr.CbrQuery;
import io.casehub.neocortex.memory.cbr.CbrRecordSchema;
import io.casehub.neocortex.memory.cbr.CbrRecordStore;
import io.casehub.neocortex.memory.cbr.FeatureValue;
import io.casehub.neocortex.memory.cbr.RetrievalMode;
import io.casehub.neocortex.memory.cbr.ScopeDecay;
import io.casehub.platform.api.path.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import org.jboss.logging.Logger;

/**
 * Case-based reasoning memory over a neocortex {@link CbrRecordStore}: retrieve similar past cases,
 * retain new ones, record how they turned out. Queries are built as CaseHub engine builds them
 * ({@code CbrRetrievalService}).
 */
public class CaseMemory {

    /** Entity cases are stored under when the caller names none. */
    public static final String DEFAULT_ENTITY = "langchain4j";

    private static final Logger LOG = Logger.getLogger(CaseMemory.class);

    private final CbrRecordStore store;
    private final CaseMemoryConfig config;
    private final Supplier<String> tenantId;
    private final Clock clock;
    private final MemoryDomain domain;
    private final Map<String, Instant> lastOutcome = new ConcurrentHashMap<>();
    private final AtomicBoolean warnedNoTenant = new AtomicBoolean();

    /**
     * @param schema the case schema; {@code null} registers an empty one (stores such as Qdrant only
     *        record outcomes for registered schemas)
     * @param tenantId the tenant per call; blank means no retrieval and no retain
     */
    public CaseMemory(CbrRecordStore store, CaseMemoryConfig config, CbrRecordSchema schema,
            Supplier<String> tenantId, Clock clock) {
        this.store = Objects.requireNonNull(store, "store");
        this.config = Objects.requireNonNull(config, "config");
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.domain = new MemoryDomain(config.domain());
        store.registerSchema(schema != null ? schema : new CbrRecordSchema(config.caseType(), List.of()));
    }

    public CaseMemoryConfig config() {
        return config;
    }

    /** The current tenant; empty (with one WARN) when the principal has none. */
    public Optional<String> tenant() {
        String tenant = tenantId.get();
        if (tenant == null || tenant.isBlank()) {
            if (warnedNoTenant.compareAndSet(false, true)) {
                LOG.warn("casehub-langchain4j-cbr: no tenancy ID for the current principal — cases are neither"
                        + " retrieved nor retained (never under another tenant)");
            }
            return Optional.empty();
        }
        return Optional.of(tenant);
    }

    /**
     * Past cases similar to the features (and, in {@code HYBRID}, to the problem text). Empty when
     * there is no tenant.
     */
    public List<PastCase> similar(String problem, Map<String, FeatureValue> features) {
        Optional<String> tenant = tenant();
        if (tenant.isEmpty()) {
            return List.of();
        }
        CbrQuery query = CbrQuery.of(tenant.get(), domain, Path.root(), config.caseType(), features, config.topK())
                .withMinSimilarity(config.minSimilarity())
                .withWeights(config.weights())
                .withRetrievalMode(config.retrievalMode())
                .withScopeDecay(new ScopeDecay.Step(1.0));
        if (config.retrievalMode() == RetrievalMode.HYBRID && problem != null && !problem.isBlank()) {
            query = query.withProblem(problem).withVectorWeight(config.vectorWeight());
        }
        return store.retrieveSimilar(query, CbrFeatureRecord.class).stream().map(CaseMemory::pastCase).toList();
    }

    /** Retains a case under {@value #DEFAULT_ENTITY}; returns its id. */
    public String retain(String problem, String solution, String outcome, double confidence,
            Map<String, FeatureValue> features) {
        return retain(problem, solution, outcome, confidence, features, DEFAULT_ENTITY);
    }

    /**
     * Retains a case and returns the id it is stored under — pass it to {@link #recordOutcome}.
     *
     * @param entityId whom the case is about (e.g. a user id), so {@code CbrRecordStore.eraseEntity}
     *        can erase it
     */
    public String retain(String problem, String solution, String outcome, double confidence,
            Map<String, FeatureValue> features, String entityId) {
        String tenant = tenant().orElseThrow(() -> new IllegalStateException(
                "No tenancy ID for the current principal — the case is not retained"));
        String caseId = UUID.randomUUID().toString();
        CbrFeatureRecord record = new CbrFeatureRecord(problem, solution, outcome,
                new Confidence(ConfidenceOrigin.STATED, confidence, null), features, null, null);
        store.store(record, config.caseType(), entityId, domain, tenant, caseId, Path.root());
        return caseId;
    }

    /**
     * Records how a case turned out ({@code successRate} in [0, 1]); neocortex moves the case's
     * confidence toward it and sets its outcome to {@code SUCCESS}, {@code PARTIAL} or {@code FAILURE}.
     */
    public void recordOutcome(String caseId, double successRate, String detail) {
        String tenant = tenant().orElseThrow(() -> new IllegalStateException(
                "No tenancy ID for the current principal — the outcome is not recorded"));
        // Serialised per case: the store drops an outcome not newer than the last one it applied, so the
        // instant is chosen and the outcome stored in one step (sequential calls in this JVM; outcomes
        // recorded at the same instant on other nodes can still be dropped by the store).
        lastOutcome.compute(caseId, (id, last) -> {
            Instant now = clock.instant();
            Instant observedAt = last != null && !now.isAfter(last) ? last.plusNanos(1) : now;
            store.recordOutcome(caseId, CbrOutcome.of(successRate, detail, observedAt), tenant);
            return observedAt;
        });
    }

    private static PastCase pastCase(CbrMatch<CbrFeatureRecord> match) {
        CbrFeatureRecord record = match.cbrRecord();
        double confidence = record.confidence() == null ? 0.0 : record.confidence().value();
        return new PastCase(match.caseId(), record.problem(), record.solution(), record.outcome(), confidence, match.score());
    }
}
