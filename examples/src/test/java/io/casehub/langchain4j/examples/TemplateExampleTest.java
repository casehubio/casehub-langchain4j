package io.casehub.langchain4j.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Keeps the templates section of the consumer guide honest: off-form answer, reprompt, typed record. */
class TemplateExampleTest {

    @Test
    void reprompts_thenBinds(@TempDir Path dir) throws Exception {
        TemplateExample.Result result = TemplateExample.run(dir);

        assertThat(result.decision()).isEqualTo(new TemplateExample.Reject("the limit is exceeded"));
        assertThat(result.modelCalls()).isEqualTo(2);
    }
}
