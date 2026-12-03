package io.casehub.langchain4j.template.quarkus;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CorpusStartupCheckTest {

    @Test
    void missingEntry_fails() {
        assertThatThrownBy(() -> CorpusStartupCheck.check(Optional.of("classpath:corpus/nope.yaml")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("corpus/nope.yaml");
    }

    @Test
    void unset_isEmpty() {
        assertThat(CorpusStartupCheck.check(Optional.empty())).isEmpty();
        assertThat(CorpusStartupCheck.check(Optional.of(" "))).isEmpty();
    }

    @Test
    void present_returnsNamespaces() {
        assertThat(CorpusStartupCheck.check(Optional.of("classpath:corpus/payments.corpus.yaml"))).hasSize(1);
    }
}
