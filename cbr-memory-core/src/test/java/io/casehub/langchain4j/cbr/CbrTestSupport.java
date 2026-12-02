package io.casehub.langchain4j.cbr;

import io.casehub.neocortex.memory.cbr.CbrMatch;
import io.casehub.neocortex.memory.cbr.CbrQuery;
import io.casehub.neocortex.memory.cbr.CbrRecord;
import io.casehub.neocortex.memory.cbr.CbrRecordSchema;
import io.casehub.neocortex.memory.cbr.CbrRecordStore;
import io.casehub.neocortex.memory.cbr.DelegatingCbrRecordStore;
import io.casehub.neocortex.memory.cbr.FeatureField;
import io.casehub.neocortex.memory.cbr.FeatureValue;
import io.casehub.neocortex.memory.cbr.inmem.InMemoryCbrRecordStore;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/** Shared fixtures: a support case schema, an in-memory store and a store that records queries. */
final class CbrTestSupport {

    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-02T10:00:00Z"), ZoneOffset.UTC);

    static final CbrRecordSchema SCHEMA = CbrRecordSchema.of("support",
            new FeatureField.Categorical("category"), new FeatureField.Numeric("amount", 0, 1000));

    private CbrTestSupport() {}

    static Map<String, FeatureValue> features(String category, double amount) {
        return Map.of("category", new FeatureValue.StringVal(category), "amount", new FeatureValue.NumberVal(amount));
    }

    static CaseMemory memory(CbrRecordStore store, String tenant) {
        return new CaseMemory(store, CaseMemoryConfig.of("support"), SCHEMA, () -> tenant, CLOCK);
    }

    /** Records every query and can be told to fail. */
    static final class RecordingStore extends DelegatingCbrRecordStore {

        final List<CbrQuery> queries = new CopyOnWriteArrayList<>();
        volatile RuntimeException failure;

        RecordingStore() {
            super(new InMemoryCbrRecordStore());
        }

        @Override
        public <C extends CbrRecord> List<CbrMatch<C>> retrieveSimilar(CbrQuery q, Class<C> ct) {
            queries.add(q);
            if (failure != null) {
                throw failure;
            }
            return super.retrieveSimilar(q, ct);
        }
    }
}
