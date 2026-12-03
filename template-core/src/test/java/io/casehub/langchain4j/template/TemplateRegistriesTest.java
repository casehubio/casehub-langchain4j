package io.casehub.langchain4j.template;

import io.casehub.template.registry.UnifiedTemplateRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TemplateRegistriesTest {

    @Test
    void readCorpus_classpath_registersNamespace() {
        UnifiedTemplateRegistry registry = TemplateRegistries.nlp(0.5);
        TemplateRegistries.register(registry, TemplateRegistries.readCorpus(List.of(TemplateTestSupport.CORPUS)));
        assertThat(registry.namespaces()).contains("payments");
    }

    @Test
    void readCorpus_directory_loadsAll(@TempDir Path dir) throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/corpus/payments.corpus.yaml")) {
            Files.copy(in, dir.resolve("payments.corpus.yaml"));
        }
        assertThat(TemplateRegistries.readCorpus(List.of(dir.toString())))
                .extracting(ns -> ns.name()).containsExactly("payments");
    }

    @Test
    void readCorpus_missingClasspath_fails() {
        assertThatThrownBy(() -> TemplateRegistries.readCorpus(List.of("classpath:corpus/nope.yaml")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("corpus/nope.yaml");
    }

    @Test
    void readCorpus_missingPath_fails(@TempDir Path dir) {
        Path missing = dir.resolve("missing.yaml");
        assertThatThrownBy(() -> TemplateRegistries.readCorpus(List.of(missing.toString())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(missing.toString());
    }

    @Test
    void readCorpus_blankEntriesSkipped() {
        assertThat(TemplateRegistries.readCorpus(List.of(" ", TemplateTestSupport.CORPUS))).hasSize(1);
    }
}
