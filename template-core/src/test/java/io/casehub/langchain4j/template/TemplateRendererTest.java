package io.casehub.langchain4j.template;

import io.casehub.langchain4j.template.TestTypes.Approve;
import io.casehub.langchain4j.template.TestTypes.Decision;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TemplateRendererTest {

    private final UnifiedTemplateRegistry registry = TemplateTestSupport.paymentsRegistry();
    private final TemplateRenderer renderer = new TemplateRenderer(registry);

    @Test
    void render_map() {
        String text = renderer.render("payments", "approve-transfer",
                Map.of("amount", new BigDecimal("5000.00"), "account", "GB82"));
        assertThat(text).startsWith("I approve the transfer of").contains("5000.00").contains("GB82");
    }

    @Test
    void render_record() {
        assertThat(renderer.render("payments", new Approve(new BigDecimal("5000"), "GB82")))
                .isEqualTo(renderer.render("payments", "approve-transfer",
                        Map.of("amount", new BigDecimal("5000"), "account", "GB82")));
    }

    @Test
    void roundTrip() {
        Approve approve = new Approve(new BigDecimal("1234.50"), "GB82-WEST-1234");
        String text = renderer.render("payments", approve);
        assertThat(new TemplateAnswers(new TemplateExtractor(registry)).bind("payments", text, Decision.class))
                .isEqualTo(approve);
    }

    @Test
    void unknownTemplate_throws() {
        assertThatThrownBy(() -> renderer.render("payments", "nope", Map.of("x", "y")))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void unannotatedRecord_throws() {
        assertThatThrownBy(() -> renderer.render("payments", new TestTypes.Unannotated("x")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
