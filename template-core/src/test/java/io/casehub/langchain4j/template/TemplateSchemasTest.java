package io.casehub.langchain4j.template;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TemplateSchemasTest {

    private final TemplateSchemas schemas = new TemplateSchemas(TemplateTestSupport.paymentsRegistry());

    @Test
    void describe_listsAllTemplates() {
        String text = schemas.describe("payments");
        assertThat(text).startsWith("Answer with exactly one of these sentences, filling in the placeholders:")
                .contains("- \"I approve the transfer of ${amount} to account ${account}\"")
                .contains("- \"I reject the transfer because ${reason}\"")
                .contains("- \"Set the priority to ${level}\" (level: one of HIGH, LOW)");
    }

    @Test
    void describe_subset_onlyThose() {
        String text = schemas.describe("payments", List.of("approve-transfer"));
        assertThat(text).contains("I approve the transfer").doesNotContain("reject");
    }

    @Test
    void describe_unknownTemplate_throws() {
        assertThatThrownBy(() -> schemas.describe("payments", List.of("nope")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("nope");
    }
}
