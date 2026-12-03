package io.casehub.langchain4j.template;

import io.casehub.langchain4j.template.TemplateBinder.Binding;
import io.casehub.langchain4j.template.TestTypes.Approve;
import io.casehub.langchain4j.template.TestTypes.Decision;
import io.casehub.langchain4j.template.TestTypes.Level;
import io.casehub.langchain4j.template.TestTypes.Priority;
import io.casehub.langchain4j.template.TestTypes.Reject;
import io.casehub.template.registry.TemplateMatch;
import io.casehub.template.registry.TemplateMatch.Matched;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TemplateBinderTest {

    private final UnifiedTemplateRegistry registry = TemplateTestSupport.paymentsRegistry();
    private final TemplateExtractor extractor = new TemplateExtractor(registry);

    @Test
    void sealed_bindsEachVariant() {
        TemplateBinder<Decision> binder = TemplateBinder.of(Decision.class);
        assertThat(binder.bind(matched(TemplateTestSupport.APPROVE)))
                .isEqualTo(new Binding.Bound<>(new Approve(new BigDecimal("5000"), "GB82-WEST-1234")));
        assertThat(binder.bind(matched(TemplateTestSupport.REJECT)))
                .isEqualTo(new Binding.Bound<>(new Reject("the limit is exceeded")));
        assertThat(binder.templates()).containsExactlyInAnyOrder("approve-transfer", "reject-transfer");
    }

    @Test
    void bind_currencyAndSeparators() {
        Binding<Approve> binding = TemplateBinder.of(Approve.class).bind(match("approve-transfer",
                Map.of("amount", "£5,000", "account", "GB82")));
        assertThat(binding).isEqualTo(new Binding.Bound<>(new Approve(new BigDecimal("5000"), "GB82")));
    }

    @Test
    void bind_kSuffix_fails() {
        Binding<Approve> binding = TemplateBinder.of(Approve.class).bind(match("approve-transfer",
                Map.of("amount", "5k", "account", "GB82")));
        assertThat(binding).isEqualTo(new Binding.Failed<Approve>(
                new BindingFailure("approve-transfer", "amount", "5k", "BigDecimal")));
    }

    @Test
    void bind_ambiguousNumbers_fail() {
        TemplateBinder<Approve> binder = TemplateBinder.of(Approve.class);
        for (String amount : List.of("1,5", "€5,00", "1e3", "5E3", "12,34,567")) {
            assertThat(binder.bind(match("approve-transfer", Map.of("amount", amount, "account", "GB82"))))
                    .as(amount).isInstanceOf(Binding.Failed.class);
        }
        assertThat(binder.bind(match("approve-transfer", Map.of("amount", "1,234,567.50", "account", "GB82"))))
                .isEqualTo(new Binding.Bound<>(new Approve(new BigDecimal("1234567.50"), "GB82")));
    }

    @Test
    void enum_caseInsensitive() {
        TemplateBinder<Priority> binder = TemplateBinder.of(Priority.class);
        assertThat(binder.bind(match("set-priority", Map.of("level", "high"))))
                .isEqualTo(new Binding.Bound<>(new Priority(Level.HIGH)));
        assertThat(binder.bind(match("set-priority", Map.of("level", "urgent"))))
                .isInstanceOf(Binding.Failed.class);
    }

    @Test
    void enum_viaRegistry_neverBoundForUnknownValue() {
        TemplateMatch match = extractor.extract("payments", "Set the priority to urgent");
        if (match instanceof Matched m) {
            assertThat(TemplateBinder.of(Priority.class).bind(m)).isNotInstanceOf(Binding.Bound.class);
        }
    }

    @Test
    void unmappedTemplate_notMapped() {
        assertThat(TemplateBinder.of(Approve.class).bind(matched(TemplateTestSupport.REJECT)))
                .isInstanceOf(Binding.NotMapped.class);
    }

    @Test
    void invalidTypes_rejected() {
        assertThatThrownBy(() -> TemplateBinder.of(TestTypes.Unannotated.class))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("@Template");
        assertThatThrownBy(() -> TemplateBinder.of(TestTypes.HalfAnnotated.class))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("NotAnnotated");
        assertThatThrownBy(() -> TemplateBinder.of(TestTypes.ListComponent.class))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("reason");
        assertThatThrownBy(() -> TemplateBinder.of(TestTypes.Duplicate.class))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("reject-transfer");
        assertThatThrownBy(() -> TemplateBinder.of(String.class))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void validateAgainst_mismatches() {
        assertThatThrownBy(() -> TemplateBinder.of(TestTypes.Wrong.class).validateAgainst(registry, "payments"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("account");
        assertThatThrownBy(() -> TemplateBinder.of(TestTypes.UnknownTemplate.class).validateAgainst(registry, "payments"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("nope");
        TemplateBinder.of(Decision.class).validateAgainst(registry, "payments");
    }

    private Matched matched(String text) {
        return (Matched) extractor.extract("payments", text);
    }

    private static Matched match(String template, Map<String, String> fields) {
        return new Matched("payments", template, 0, fields, 1.0, 0);
    }
}
