package io.casehub.langchain4j.cbr.quarkus;

import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import io.casehub.langchain4j.cbr.CaseFeatureExtractor;
import io.casehub.neocortex.memory.cbr.DelegatingCbrRecordStore;
import io.casehub.neocortex.memory.cbr.FeatureValue;
import io.casehub.neocortex.memory.cbr.inmem.InMemoryCbrRecordStore;
import io.quarkus.arc.DefaultBean;
import io.quarkus.arc.properties.IfBuildProperty;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import java.util.List;
import java.util.Map;

/** Beans switched on per test profile by {@code casehub.test.cbr}. */
public final class TestBeans {

    private TestBeans() {}

    /** The application's own default retriever: must stay the default. */
    @ApplicationScoped
    public static class AppRetriever implements ContentRetriever {
        @Override
        public List<Content> retrieve(dev.langchain4j.rag.query.Query query) {
            return List.of(Content.from("app document"));
        }
    }

    @ApplicationScoped
    @IfBuildProperty(name = "casehub.test.cbr.extractor", stringValue = "true")
    public static class CategoryExtractor implements CaseFeatureExtractor {
        @Override
        public Map<String, FeatureValue> extract(dev.langchain4j.rag.query.Query query) {
            int colon = query.text().indexOf(':');
            return colon < 0 ? Map.of() : Map.of("category", new FeatureValue.StringVal(query.text().substring(0, colon)));
        }
    }

    /** A default-bean store, like neocortex's NoOpCbrRecordStore. */
    @IfBuildProperty(name = "casehub.test.cbr.default-store", stringValue = "true")
    public static class DefaultStoreProducer {
        @Produces
        @DefaultBean
        @ApplicationScoped
        io.casehub.neocortex.memory.cbr.CbrRecordStore noOpStore() {
            return new DelegatingCbrRecordStore(new InMemoryCbrRecordStore()) {};
        }
    }
}
