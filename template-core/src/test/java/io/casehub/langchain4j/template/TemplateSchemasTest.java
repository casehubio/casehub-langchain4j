package io.casehub.langchain4j.template;

import io.casehub.template.registry.TemplateDefinition;
import io.casehub.template.registry.TemplateNamespace;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import io.casehub.yaml.core.resolver.VariableConstraint;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
    void describe_marksOptionalVariables() {
        UnifiedTemplateRegistry registry = TemplateRegistries.nlp(0.5);
        Map<String, TemplateDefinition> templates = new LinkedHashMap<>();
        templates.put("hold", new TemplateDefinition("hold", List.of("Hold the transfer for ${days} days ${note}"),
                Map.of("days", VariableConstraint.string(), "note", VariableConstraint.string().optional())));
        templates.put("route", new TemplateDefinition("route", List.of("Route it to ${desk}"),
                Map.of("desk", VariableConstraint.enumOf("FRAUD", "OPS").optional())));
        registry.register(new TemplateNamespace("ops", templates));

        String text = new TemplateSchemas(registry).describe("ops");

        assertThat(text).contains("- \"Hold the transfer for ${days} days ${note}\" (note: optional)")
                .contains("- \"Route it to ${desk}\" (desk: optional, one of FRAUD, OPS)")
                .doesNotContain("days: optional");
    }

    @Test
    void describe_unknownTemplate_throws() {
        assertThatThrownBy(() -> schemas.describe("payments", List.of("nope")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("nope");
    }
}
