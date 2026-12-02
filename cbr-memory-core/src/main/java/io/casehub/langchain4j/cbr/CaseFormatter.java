package io.casehub.langchain4j.cbr;

import java.util.Locale;

/** The text the model reads for one past case. */
@FunctionalInterface
public interface CaseFormatter {

    String format(PastCase pastCase);

    /**
     * {@code Similar past case (similarity 0.87):}, then {@code Problem:}, {@code Solution:} and
     * {@code Outcome:} lines (the last omitted when there is no outcome).
     */
    static CaseFormatter defaultFormatter() {
        return c -> {
            String text = String.format(Locale.ROOT, "Similar past case (similarity %.2f):%nProblem: %s%nSolution: %s",
                    c.score(), c.problem(), c.solution()).replace(System.lineSeparator(), "\n");
            return c.outcome() == null ? text : text + "\nOutcome: " + c.outcome();
        };
    }
}
