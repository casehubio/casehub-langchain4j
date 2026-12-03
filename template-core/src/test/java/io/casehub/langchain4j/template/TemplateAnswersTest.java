package io.casehub.langchain4j.template;

import io.casehub.langchain4j.template.TestTypes.Approve;
import io.casehub.langchain4j.template.TestTypes.Decision;
import io.casehub.template.registry.TemplateMatch.Unmatched;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class TemplateAnswersTest {

    private final TemplateAnswers answers = new TemplateAnswers(new TemplateExtractor(TemplateTestSupport.paymentsRegistry()));

    @Test
    void bind_returnsRecord() {
        Decision decision = answers.bind("payments", "Sure! " + TemplateTestSupport.APPROVE + ". Anything else?",
                Decision.class);
        assertThat(decision).isEqualTo(new Approve(new BigDecimal("5000"), "GB82-WEST-1234"));
    }

    @Test
    void bind_unmatched_throwsWithMatch() {
        TemplateExtractionException e = catchThrowableOfType(TemplateExtractionException.class,
                () -> answers.bind("payments", "The weather is nice today.", Decision.class));
        assertThat(e.match()).isInstanceOf(Unmatched.class);
        assertThat(e.failure()).isEmpty();
    }

    @Test
    void bind_bindingFailure_carriesIt() {
        TemplateExtractionException e = catchThrowableOfType(TemplateExtractionException.class,
                () -> answers.bind("payments", "I approve the transfer of 5k to account GB82", Decision.class));
        assertThat(e.failure()).hasValueSatisfying(f -> assertThat(f.field()).isEqualTo("amount"));
    }

    @Test
    void bind_prefersSentenceOfTheRequestedType() {
        assertThat(answers.bind("payments", TemplateTestSupport.REJECT + ". " + TemplateTestSupport.APPROVE,
                Approve.class)).isEqualTo(new Approve(new BigDecimal("5000"), "GB82-WEST-1234"));
    }

    @Test
    void tryBind_emptyOnFailure() {
        assertThat(answers.tryBind("payments", "The weather is nice today.", Decision.class)).isEmpty();
        assertThat(answers.tryBind("payments", TemplateTestSupport.REJECT, Decision.class)).isPresent();
    }

    @Test
    void binder_cachedPerType() {
        assertThat(answers.binder(Decision.class)).isSameAs(answers.binder(Decision.class));
    }
}
