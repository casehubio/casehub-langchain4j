package io.casehub.langchain4j.template.quarkus;

import io.casehub.langchain4j.template.Template;

import java.math.BigDecimal;

final class TestRecords {

    static final String APPROVE = "I approve the transfer of 5000 to account GB82-WEST-1234";
    static final String REJECT = "I reject the transfer because the limit is exceeded";
    static final String NOVEL = "Go ahead and send 5000 over to GB82";
    static final String SEEDED = "I okay the transfer of 10 to account X";

    private TestRecords() {}

    sealed interface Decision permits Approve, Reject {}

    @Template("approve-transfer")
    record Approve(BigDecimal amount, String account) implements Decision {}

    @Template("reject-transfer")
    record Reject(String reason) implements Decision {}
}
