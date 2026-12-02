package io.casehub.langchain4j.cbr;

import dev.langchain4j.rag.query.Query;
import io.casehub.neocortex.memory.cbr.FeatureValue;
import java.util.Map;

/**
 * The CBR features of a query — the developer declares them, as CaseHub engine's {@code CbrConfig}
 * does. The query carries the text and LangChain4j metadata (chat message, chat memory, invocation
 * context with {@code InvocationParameters}), so structured values an AI service passes can be used.
 * An empty map means nothing to compare: no retrieval.
 */
@FunctionalInterface
public interface CaseFeatureExtractor {

    Map<String, FeatureValue> extract(Query query);
}
