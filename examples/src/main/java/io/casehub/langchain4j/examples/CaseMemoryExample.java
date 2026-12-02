package io.casehub.langchain4j.examples;

import dev.langchain4j.rag.query.Query;
import io.casehub.langchain4j.cbr.CaseFeatureExtractor;
import io.casehub.langchain4j.cbr.CaseMemory;
import io.casehub.langchain4j.cbr.CaseMemoryConfig;
import io.casehub.langchain4j.cbr.CaseMemoryContentRetriever;
import io.casehub.neocortex.memory.cbr.CbrRecordSchema;
import io.casehub.neocortex.memory.cbr.FeatureField;
import io.casehub.neocortex.memory.cbr.FeatureValue;
import io.casehub.neocortex.memory.cbr.inmem.InMemoryCbrRecordStore;
import java.time.Clock;
import java.util.Map;

/**
 * Case memory: retain how support problems were solved, retrieve the closest one for a new question,
 * and learn from how it turned out.
 *
 * <p>In an application the Quarkus or Spring module builds {@link CaseMemory} from the store bean and
 * {@code casehub.langchain4j.cbr.*} properties, and the {@code caseMemory} retriever joins your
 * augmentor. This example builds both by hand on neocortex's in-memory store.
 */
public final class CaseMemoryExample {

    /** The retrieved text and the case's confidence before and after a successful outcome. */
    public record Result(String retrievedText, double confidenceBefore, double confidenceAfter) {}

    private CaseMemoryExample() {}

    public static Result run() {
        CbrRecordSchema schema = CbrRecordSchema.of("support",
                new FeatureField.Categorical("category"), new FeatureField.Categorical("channel"));
        CaseMemory memory = new CaseMemory(new InMemoryCbrRecordStore(), CaseMemoryConfig.of("support"), schema,
                () -> "acme", Clock.systemUTC());

        String payments = memory.retain("Card payment declined at checkout", "retry the payment with 3-D Secure",
                "resolved", 0.7, features("payments", "web"));
        memory.retain("Cannot log in after the update", "reset the password from the login page",
                "resolved", 0.9, features("account", "web"));

        // Features come from the question; an AI service could also pass them as InvocationParameters.
        CaseFeatureExtractor extractor = query -> query.text().toLowerCase().contains("card")
                ? features("payments", "web")
                : features("account", "web");
        CaseMemoryContentRetriever retriever = new CaseMemoryContentRetriever(memory, extractor);

        String retrieved = retriever.retrieve(Query.from("My card keeps getting rejected")).get(0).textSegment().text();
        double before = memory.similar(null, features("payments", "web")).get(0).confidence();
        memory.recordOutcome(payments, 1.0, "the customer paid on retry");
        double after = memory.similar(null, features("payments", "web")).get(0).confidence();
        return new Result(retrieved, before, after);
    }

    private static Map<String, FeatureValue> features(String category, String channel) {
        return Map.of("category", new FeatureValue.StringVal(category), "channel", new FeatureValue.StringVal(channel));
    }
}
