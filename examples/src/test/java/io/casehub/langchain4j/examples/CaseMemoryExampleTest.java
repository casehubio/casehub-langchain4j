package io.casehub.langchain4j.examples;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Keeps the case memory section of the consumer guide honest: retain, retrieve, learn. */
class CaseMemoryExampleTest {

    @Test
    void retainRetrieveLearn() {
        CaseMemoryExample.Result result = CaseMemoryExample.run();

        assertThat(result.retrievedText()).contains("retry the payment with 3-D Secure");
        assertThat(result.retrievedText()).doesNotContain("reset the password");
        assertThat(result.confidenceAfter()).isGreaterThan(result.confidenceBefore());
    }
}
