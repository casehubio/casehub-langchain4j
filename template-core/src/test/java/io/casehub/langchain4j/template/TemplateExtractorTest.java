package io.casehub.langchain4j.template;

import io.casehub.template.registry.TemplateMatch;
import io.casehub.template.registry.TemplateMatch.Matched;
import io.casehub.template.registry.TemplateMatch.Unmatched;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TemplateExtractorTest {

    private final TemplateExtractor extractor = new TemplateExtractor(TemplateTestSupport.paymentsRegistry());

    @Test
    void exactSentence_matched() {
        assertApprove(extractor.extract("payments", TemplateTestSupport.APPROVE));
    }

    @Test
    void politeWrapper_matchesSentence() {
        assertApprove(extractor.extract("payments",
                "Sure! " + TemplateTestSupport.APPROVE + ". Let me know if you need anything else."));
    }

    @Test
    void trailingPeriod_notInField() {
        assertApprove(extractor.extract("payments", TemplateTestSupport.APPROVE + "."));
    }

    @Test
    void abbreviationBeforeNumber_keepsWholeValue() {
        TemplateMatch match = extractor.extract("payments",
                "Sure! I approve the transfer of 5000 to account No. 12345. Thanks.");
        assertThat(match).isInstanceOf(Matched.class);
        assertThat(((Matched) match).fields()).containsEntry("account", "No. 12345");
    }

    @Test
    void titleAbbreviation_keepsWholeValue() {
        TemplateMatch match = extractor.extract("payments",
                "Okay. I reject the transfer because Mr. Smith is unverified. Sorry.");
        assertThat(match).isInstanceOf(Matched.class);
        assertThat(((Matched) match).fields()).containsEntry("reason", "Mr. Smith is unverified");
    }

    @Test
    void expectedTemplates_laterMappedSentenceWins() {
        TemplateMatch match = extractor.extract("payments",
                TemplateTestSupport.REJECT + ". " + TemplateTestSupport.APPROVE + ".",
                Set.of("approve-transfer"));
        assertApprove(match);
    }

    @Test
    void expectedTemplates_noneMapped_returnsFirstMatch() {
        TemplateMatch match = extractor.extract("payments", TemplateTestSupport.REJECT, Set.of("approve-transfer"));
        assertThat(match).isInstanceOf(Matched.class);
        assertThat(((Matched) match).templateName()).isEqualTo("reject-transfer");
    }

    @Test
    void multiline_matchesLine() {
        assertApprove(extractor.extract("payments", "Here is my decision:\n" + TemplateTestSupport.APPROVE));
    }

    @Test
    void unrelated_unmatched() {
        String text = "The weather is nice today.";
        TemplateMatch match = extractor.extract("payments", text);
        assertThat(match).isInstanceOf(Unmatched.class);
        assertThat(((Unmatched) match).input()).isEqualTo(text);
    }

    @Test
    void unknownNamespace_throws() {
        assertThatThrownBy(() -> extractor.extract("nope", TemplateTestSupport.APPROVE))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void inflection_matched() {
        TemplateMatch match = extractor.extract("payments",
                "I approved the transfer of 5000 to account GB82-WEST-1234");
        assertThat(match).isInstanceOf(Matched.class);
        assertThat(((Matched) match).templateName()).isEqualTo("approve-transfer");
    }

    private static void assertApprove(TemplateMatch match) {
        assertThat(match).isInstanceOf(Matched.class);
        Matched matched = (Matched) match;
        assertThat(matched.templateName()).isEqualTo("approve-transfer");
        assertThat(matched.fields()).isEqualTo(Map.of("amount", "5000", "account", "GB82-WEST-1234"));
    }
}
