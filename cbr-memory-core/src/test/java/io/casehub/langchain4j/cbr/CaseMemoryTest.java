package io.casehub.langchain4j.cbr;

import static io.casehub.langchain4j.cbr.CbrTestSupport.features;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.casehub.langchain4j.cbr.CbrTestSupport.RecordingStore;
import io.casehub.neocortex.memory.cbr.RetrievalMode;
import io.casehub.neocortex.memory.cbr.inmem.InMemoryCbrRecordStore;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CaseMemoryTest {

    @Test
    void retainThenSimilar_returnsCase() {
        CaseMemory memory = CbrTestSupport.memory(new InMemoryCbrRecordStore(), "acme");
        String id = memory.retain("card declined", "retry with 3DS", "resolved", 0.8, features("payments", 120));

        List<PastCase> found = memory.similar(null, features("payments", 110));

        assertThat(found).singleElement().satisfies(c -> {
            assertThat(c.caseId()).isEqualTo(id);
            assertThat(c.problem()).isEqualTo("card declined");
            assertThat(c.solution()).isEqualTo("retry with 3DS");
            assertThat(c.outcome()).isEqualTo("resolved");
            assertThat(c.score()).isPositive();
        });
    }

    @Test
    void similar_respectsTopKAndCaseType() {
        InMemoryCbrRecordStore store = new InMemoryCbrRecordStore();
        CaseMemory memory = CbrTestSupport.memory(store, "acme");
        for (int i = 0; i < 5; i++) {
            memory.retain("problem " + i, "solution " + i, null, 0.8, features("payments", 100 + i));
        }
        CaseMemory other = new CaseMemory(store, CaseMemoryConfig.of("other"), null, () -> "acme", CbrTestSupport.CLOCK);
        other.retain("other problem", "other solution", null, 0.9, features("payments", 100));

        List<PastCase> found = memory.similar(null, features("payments", 100));

        assertThat(found).hasSize(3).noneMatch(c -> c.problem().equals("other problem"));
    }

    @Test
    void recordOutcome_movesConfidence() {
        InMemoryCbrRecordStore store = new InMemoryCbrRecordStore();
        CaseMemory memory = CbrTestSupport.memory(store, "acme");
        String id = memory.retain("card declined", "retry with 3DS", "resolved", 0.8, features("payments", 120));

        memory.recordOutcome(id, 1.0, "worked");

        PastCase after = memory.similar(null, features("payments", 120)).get(0);
        assertThat(after.confidence()).isGreaterThan(0.8);
        assertThat(after.outcome()).isEqualTo("SUCCESS");
    }

    @Test
    void recordOutcome_twiceSameInstant_bothApplied() {
        InMemoryCbrRecordStore store = new InMemoryCbrRecordStore();
        CaseMemory memory = CbrTestSupport.memory(store, "acme");
        String id = memory.retain("card declined", "retry with 3DS", "resolved", 0.8, features("payments", 120));

        memory.recordOutcome(id, 0.0, "failed");
        double afterOne = memory.similar(null, features("payments", 120)).get(0).confidence();
        memory.recordOutcome(id, 0.0, "failed again");
        double afterTwo = memory.similar(null, features("payments", 120)).get(0).confidence();

        assertThat(afterTwo).isLessThan(afterOne);
    }

    @Test
    void blankTenant_neitherRetrievesNorRetains() {
        RecordingStore store = new RecordingStore();
        CaseMemory acme = CbrTestSupport.memory(store, "acme");
        acme.retain("card declined", "retry with 3DS", null, 0.8, features("payments", 120));
        CaseMemory blank = CbrTestSupport.memory(store, "");

        assertThat(blank.similar(null, features("payments", 120))).isEmpty();
        assertThat(store.queries).isEmpty();
        assertThatThrownBy(() -> blank.retain("x", "y", null, 0.5, features("payments", 1)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(acme.similar(null, features("payments", 1))).hasSize(1);
    }

    @Test
    void otherTenant_notReturned() {
        InMemoryCbrRecordStore store = new InMemoryCbrRecordStore();
        CbrTestSupport.memory(store, "acme").retain("card declined", "retry", null, 0.8, features("payments", 120));

        assertThat(CbrTestSupport.memory(store, "globex").similar(null, features("payments", 120))).isEmpty();
    }

    @Test
    void hybrid_sendsProblem_featureOnly_doesNot() {
        RecordingStore store = new RecordingStore();
        CaseMemory featureOnly = CbrTestSupport.memory(store, "acme");
        CaseMemoryConfig hybridConfig = new CaseMemoryConfig("solution", "support", 3, 0.0, Map.of(), RetrievalMode.HYBRID, 0.5);
        CaseMemory hybrid = new CaseMemory(store, hybridConfig, CbrTestSupport.SCHEMA, () -> "acme", CbrTestSupport.CLOCK);

        featureOnly.similar("card declined", features("payments", 120));
        hybrid.similar("card declined", features("payments", 120));

        assertThat(store.queries.get(0).problem()).isNull();
        assertThat(store.queries.get(0).retrievalMode()).isEqualTo(RetrievalMode.FEATURE_ONLY);
        assertThat(store.queries.get(1).problem()).isEqualTo("card declined");
        assertThat(store.queries.get(1).vectorWeight()).isEqualTo(0.5);
        assertThat(store.queries.get(1).tenantId()).isEqualTo("acme");
    }

    @Test
    void config_rejectsBlankCaseType() {
        assertThatThrownBy(() -> CaseMemoryConfig.of(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CaseMemoryConfig("solution", "support", 0, 0.0, Map.of(), RetrievalMode.FEATURE_ONLY, 0.5))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void concurrentOutcomes_sameCase_bothApplied() throws Exception {
        java.util.concurrent.CountDownLatch secondDone = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        InMemoryCbrRecordStore inner = new InMemoryCbrRecordStore();
        // The first outcome reaches the store only after the second has (or after 500 ms).
        io.casehub.neocortex.memory.cbr.CbrRecordStore store = new io.casehub.neocortex.memory.cbr.DelegatingCbrRecordStore(inner) {
            @Override
            public void recordOutcome(String caseId, io.casehub.neocortex.memory.cbr.CbrOutcome outcome, String tenantId) {
                if (calls.incrementAndGet() == 1) {
                    try {
                        secondDone.await(500, java.util.concurrent.TimeUnit.MILLISECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    super.recordOutcome(caseId, outcome, tenantId);
                } else {
                    super.recordOutcome(caseId, outcome, tenantId);
                    secondDone.countDown();
                }
            }
        };
        CaseMemory memory = CbrTestSupport.memory(store, "acme");
        String id = memory.retain("card declined", "retry", null, 0.8, features("payments", 120));

        Thread first = new Thread(() -> memory.recordOutcome(id, 0.0, "first"));
        first.start();
        while (calls.get() == 0) {
            Thread.onSpinWait();
        }
        Thread second = new Thread(() -> memory.recordOutcome(id, 0.0, "second"));
        second.start();
        first.join();
        second.join();

        assertThat(memory.similar(null, features("payments", 120)).get(0).confidence())
                .isCloseTo(0.8 * 0.8 * 0.8, org.assertj.core.data.Offset.offset(1e-9));
    }
}
