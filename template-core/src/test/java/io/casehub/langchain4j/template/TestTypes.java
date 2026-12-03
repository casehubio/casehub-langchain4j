package io.casehub.langchain4j.template;

import java.math.BigDecimal;
import java.util.List;

/** Record types bound to the {@code payments} test corpus. */
final class TestTypes {

    private TestTypes() {}

    sealed interface Decision permits Approve, Reject {}

    @Template("approve-transfer")
    record Approve(BigDecimal amount, String account) implements Decision {}

    @Template("reject-transfer")
    record Reject(String reason) implements Decision {}

    enum Level { LOW, HIGH }

    @Template("set-priority")
    record Priority(Level level) {}

    /** Missing the {@code account} variable. */
    @Template("approve-transfer")
    record Wrong(BigDecimal amount) {}

    @Template("nope")
    record UnknownTemplate(String x) {}

    record Unannotated(String reason) {}

    sealed interface HalfAnnotated permits Annotated, NotAnnotated {}

    @Template("reject-transfer")
    record Annotated(String reason) implements HalfAnnotated {}

    record NotAnnotated(String reason) implements HalfAnnotated {}

    @Template("reject-transfer")
    record ListComponent(List<String> reason) {}

    sealed interface Duplicate permits First, Second {}

    @Template("reject-transfer")
    record First(String reason) implements Duplicate {}

    @Template("reject-transfer")
    record Second(String reason) implements Duplicate {}
}
