package io.casehub.langchain4j.cbr;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.ContentMetadata;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.query.Query;
import io.casehub.neocortex.memory.cbr.FeatureValue;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jboss.logging.Logger;

/**
 * Past cases similar to the query, as content the model reads. Each content's segment metadata carries
 * {@value #CASE_ID_KEY} (for {@link CaseMemory#recordOutcome}), {@value #SCORE_KEY} and
 * {@value #TENANT_KEY}; there is no {@code source_document_id} — cases are not documents. A CBR failure
 * never fails the question: it is logged and nothing is returned.
 */
public class CaseMemoryContentRetriever implements ContentRetriever {

    public static final String CASE_ID_KEY = "cbr_case_id";
    public static final String SCORE_KEY = "cbr_score";
    /** The tenancy decorator's key, so it keeps these contents. */
    public static final String TENANT_KEY = "casehub_tenant_id";

    private static final Logger LOG = Logger.getLogger(CaseMemoryContentRetriever.class);

    private final CaseMemory memory;
    private final CaseFeatureExtractor extractor;
    private final CaseFormatter formatter;

    public CaseMemoryContentRetriever(CaseMemory memory, CaseFeatureExtractor extractor) {
        this(memory, extractor, CaseFormatter.defaultFormatter());
    }

    public CaseMemoryContentRetriever(CaseMemory memory, CaseFeatureExtractor extractor, CaseFormatter formatter) {
        this.memory = Objects.requireNonNull(memory, "memory");
        this.extractor = Objects.requireNonNull(extractor, "extractor");
        this.formatter = Objects.requireNonNull(formatter, "formatter");
    }

    @Override
    public List<Content> retrieve(Query query) {
        try {
            Map<String, FeatureValue> features = extractor.extract(query);
            if (features == null || features.isEmpty()) {
                LOG.debugf("casehub-langchain4j-cbr: no features for the query — no case retrieval");
                return List.of();
            }
            Optional<String> tenant = memory.tenant();
            if (tenant.isEmpty()) {
                return List.of();
            }
            return memory.similar(query.text(), features).stream().map(c -> content(c, tenant.get())).toList();
        } catch (RuntimeException e) {
            LOG.warnf(e, "casehub-langchain4j-cbr: case retrieval failed — answering without past cases");
            return List.of();
        }
    }

    private Content content(PastCase pastCase, String tenant) {
        Metadata metadata = new Metadata()
                .put(CASE_ID_KEY, pastCase.caseId())
                .put(SCORE_KEY, pastCase.score())
                .put(TENANT_KEY, tenant);
        return Content.from(TextSegment.from(formatter.format(pastCase), metadata),
                Map.of(ContentMetadata.SCORE, pastCase.score()));
    }
}
