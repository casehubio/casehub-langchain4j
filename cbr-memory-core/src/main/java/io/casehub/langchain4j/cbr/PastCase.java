package io.casehub.langchain4j.cbr;

/**
 * A retrieved case.
 *
 * @param caseId the id {@link CaseMemory#retain} returned — pass it to {@link CaseMemory#recordOutcome}
 * @param outcome the outcome as stored; after the first recorded outcome neocortex sets it to
 *        {@code SUCCESS}, {@code PARTIAL} or {@code FAILURE}
 * @param confidence the case's confidence, moved by recorded outcomes
 * @param score similarity to the query
 */
public record PastCase(String caseId, String problem, String solution, String outcome, double confidence, double score) {}
