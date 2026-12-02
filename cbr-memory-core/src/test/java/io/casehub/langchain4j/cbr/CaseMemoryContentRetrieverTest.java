package io.casehub.langchain4j.cbr;

import static io.casehub.langchain4j.cbr.CbrTestSupport.features;
import static org.assertj.core.api.Assertions.assertThat;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.invocation.InvocationContext;
import dev.langchain4j.invocation.InvocationParameters;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.ContentMetadata;
import dev.langchain4j.rag.query.Metadata;
import dev.langchain4j.rag.query.Query;
import io.casehub.langchain4j.cbr.CbrTestSupport.RecordingStore;
import io.casehub.neocortex.memory.cbr.FeatureValue;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class CaseMemoryContentRetrieverTest {

    /** Reads "<category>: <text>" from the query. */
    static final CaseFeatureExtractor CATEGORY = query -> {
        int colon = query.text().indexOf(':');
        return colon < 0 ? Map.of() : Map.of("category", new FeatureValue.StringVal(query.text().substring(0, colon)));
    };

    final RecordingStore store = new RecordingStore();
    final CaseMemory memory = CbrTestSupport.memory(store, "acme");

    @Test
    void retrieve_returnsFormattedCases() {
        memory.retain("card declined", "retry with 3DS", "resolved", 0.8, features("payments", 120));

        List<Content> contents = new CaseMemoryContentRetriever(memory, CATEGORY).retrieve(Query.from("payments: my card fails"));

        assertThat(contents).singleElement().satisfies(c -> assertThat(c.textSegment().text()).matches(
                "Similar past case \\(similarity \\d\\.\\d{2}\\):\nProblem: card declined\nSolution: retry with 3DS\nOutcome: resolved"));
    }

    @Test
    void outcomeLine_omittedWhenNull() {
        memory.retain("card declined", "retry with 3DS", null, 0.8, features("payments", 120));

        String text = new CaseMemoryContentRetriever(memory, CATEGORY).retrieve(Query.from("payments: x")).get(0).textSegment().text();

        assertThat(text).doesNotContain("Outcome:").endsWith("Solution: retry with 3DS");
    }

    @Test
    void retrieve_setsMetadata_noSourceDocumentId() {
        String id = memory.retain("card declined", "retry with 3DS", "resolved", 0.8, features("payments", 120));

        Content content = new CaseMemoryContentRetriever(memory, CATEGORY).retrieve(Query.from("payments: x")).get(0);

        var metadata = content.textSegment().metadata();
        assertThat(metadata.getString(CaseMemoryContentRetriever.CASE_ID_KEY)).isEqualTo(id);
        assertThat(metadata.getDouble(CaseMemoryContentRetriever.SCORE_KEY)).isPositive();
        assertThat(metadata.getString(CaseMemoryContentRetriever.TENANT_KEY)).isEqualTo("acme");
        assertThat(metadata.containsKey("source_document_id")).isFalse();
        assertThat(content.metadata().get(ContentMetadata.SCORE)).isEqualTo(metadata.getDouble(CaseMemoryContentRetriever.SCORE_KEY));
    }

    @Test
    void emptyFeatures_noRetrieval() {
        memory.retain("card declined", "retry", null, 0.8, features("payments", 120));

        assertThat(new CaseMemoryContentRetriever(memory, query -> Map.of()).retrieve(Query.from("anything"))).isEmpty();
        assertThat(store.queries).isEmpty();
    }

    @Test
    void storeFailure_returnsEmpty() {
        store.failure = new RuntimeException("store down");

        assertThat(new CaseMemoryContentRetriever(memory, CATEGORY).retrieve(Query.from("payments: x"))).isEmpty();
    }

    @Test
    void extractorFailure_returnsEmpty() {
        CaseFeatureExtractor broken = query -> {
            throw new IllegalStateException("broken");
        };

        assertThat(new CaseMemoryContentRetriever(memory, broken).retrieve(Query.from("payments: x"))).isEmpty();
    }

    @Test
    void customFormatter_used() {
        memory.retain("card declined", "retry with 3DS", null, 0.8, features("payments", 120));

        List<Content> contents = new CaseMemoryContentRetriever(memory, CATEGORY, c -> "Try: " + c.solution())
                .retrieve(Query.from("payments: x"));

        assertThat(contents.get(0).textSegment().text()).isEqualTo("Try: retry with 3DS");
    }

    @Test
    void extractorSeesInvocationParameters() {
        AtomicReference<Query> seen = new AtomicReference<>();
        InvocationParameters parameters = new InvocationParameters();
        parameters.put("customerTier", "gold");
        UserMessage message = UserMessage.from("payments: x");
        Query query = Query.from("payments: x", Metadata.builder().chatMessage(message)
                .invocationContext(InvocationContext.builder().invocationParameters(parameters).build()).build());

        new CaseMemoryContentRetriever(memory, q -> {
            seen.set(q);
            return Map.of();
        }).retrieve(query);

        assertThat(seen.get().metadata().invocationParameters().<String>get("customerTier")).isEqualTo("gold");
    }
}
