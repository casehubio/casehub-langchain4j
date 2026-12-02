package io.casehub.langchain4j.cbr.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.query.Query;
import io.casehub.langchain4j.cbr.CaseFeatureExtractor;
import io.casehub.langchain4j.cbr.CaseMemory;
import io.casehub.langchain4j.tenancy.spring.TenancyAutoConfiguration;
import io.casehub.langchain4j.tracking.RecordingTracker;
import io.casehub.langchain4j.tracking.TrackingContentRetriever;
import io.casehub.langchain4j.tracking.spring.TrackingAutoConfiguration;
import io.casehub.neocortex.memory.cbr.CbrRecordStore;
import io.casehub.neocortex.memory.cbr.FeatureValue;
import io.casehub.neocortex.memory.cbr.inmem.InMemoryCbrRecordStore;
import io.casehub.neocortex.rag.RetrievalTracker;
import io.casehub.platform.api.identity.CurrentPrincipal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class CaseMemoryAutoConfigurationTest {

    static final CaseFeatureExtractor CATEGORY = query -> {
        int colon = query.text().indexOf(':');
        return colon < 0 ? Map.of() : Map.of("category", new FeatureValue.StringVal(query.text().substring(0, colon)));
    };

    final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CaseMemoryAutoConfiguration.class));

    static Map<String, FeatureValue> payments() {
        return Map.of("category", new FeatureValue.StringVal("payments"));
    }

    @Test
    void store_registersCaseMemory_andRetrieverWithExtractor() {
        runner.withBean(CbrRecordStore.class, InMemoryCbrRecordStore::new)
                .withBean(CaseFeatureExtractor.class, () -> CATEGORY)
                .withPropertyValues("casehub.langchain4j.cbr.case-type=support")
                .run(context -> {
                    CaseMemory memory = context.getBean(CaseMemory.class);
                    memory.retain("card declined", "retry with 3DS", null, 0.8, payments());
                    ContentRetriever retriever = context.getBean(CaseMemoryAutoConfiguration.RETRIEVER_BEAN_NAME, ContentRetriever.class);
                    assertThat(retriever.retrieve(Query.from("payments: x"))).singleElement()
                            .satisfies(c -> assertThat(c.textSegment().text()).contains("retry with 3DS"));
                });
    }

    @Test
    void noExtractor_noRetriever() {
        runner.withBean(CbrRecordStore.class, InMemoryCbrRecordStore::new)
                .withPropertyValues("casehub.langchain4j.cbr.case-type=support")
                .run(context -> {
                    assertThat(context).hasSingleBean(CaseMemory.class);
                    assertThat(context).doesNotHaveBean(CaseMemoryAutoConfiguration.RETRIEVER_BEAN_NAME);
                });
    }

    @Test
    void noStore_nothing() {
        runner.withBean(CaseFeatureExtractor.class, () -> CATEGORY).run(context -> {
            assertThat(context).doesNotHaveBean(CaseMemory.class);
            assertThat(context).doesNotHaveBean(CaseMemoryAutoConfiguration.RETRIEVER_BEAN_NAME);
        });
    }

    @Test
    void missingCaseType_failsContext() {
        runner.withBean(CbrRecordStore.class, InMemoryCbrRecordStore::new).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("casehub.langchain4j.cbr.case-type");
        });
    }

    @Test
    void withTrackingAndTenancy_caseRetrieverKeepsContents_notTracked() {
        RecordingTracker tracker = new RecordingTracker();
        CurrentPrincipal principal = mock(CurrentPrincipal.class);
        when(principal.tenancyId()).thenReturn("acme");
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        CaseMemoryAutoConfiguration.class, TrackingAutoConfiguration.class, TenancyAutoConfiguration.class))
                .withBean(CbrRecordStore.class, InMemoryCbrRecordStore::new)
                .withBean(CaseFeatureExtractor.class, () -> CATEGORY)
                .withBean(RetrievalTracker.class, () -> tracker)
                .withBean(CurrentPrincipal.class, () -> principal)
                .withPropertyValues("casehub.langchain4j.cbr.case-type=support")
                .run(context -> {
                    context.getBean(CaseMemory.class).retain("card declined", "retry with 3DS", null, 0.8, payments());
                    ContentRetriever retriever = context.getBean(CaseMemoryAutoConfiguration.RETRIEVER_BEAN_NAME, ContentRetriever.class);

                    assertThat(retriever).isNotInstanceOf(TrackingContentRetriever.class);
                    assertThat(retriever.retrieve(Query.from("payments: x"))).hasSize(1);
                    assertThat(tracker.records).isEmpty();
                });
    }

    static class AppConsumer {
        final ContentRetriever retriever;

        AppConsumer(ContentRetriever retriever) {
            this.retriever = retriever;
        }
    }

    @Test
    void appRetriever_staysTheUnqualifiedCandidate() {
        ContentRetriever app = query -> java.util.List.of();
        runner.withBean(CbrRecordStore.class, InMemoryCbrRecordStore::new)
                .withBean(CaseFeatureExtractor.class, () -> CATEGORY)
                .withBean("appRetriever", ContentRetriever.class, () -> app)
                .withBean(AppConsumer.class)
                .withPropertyValues("casehub.langchain4j.cbr.case-type=support")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(AppConsumer.class).retriever).isSameAs(app);
                    assertThat(context).hasBean(CaseMemoryAutoConfiguration.RETRIEVER_BEAN_NAME);
                });
    }
}
