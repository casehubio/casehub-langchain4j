package io.casehub.langchain4j.cbr.quarkus;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class MissingCaseTypeTest {

    @Test
    void missingCaseType_namesProperty() {
        assertThatThrownBy(() -> CaseMemoryBeans.caseType(Optional.empty()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("casehub.langchain4j.cbr.case-type");
    }
}
