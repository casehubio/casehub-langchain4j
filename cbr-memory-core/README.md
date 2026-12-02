# casehub-langchain4j-cbr-memory

Case-based reasoning for LangChain4j: retrieve similar past cases as RAG content, retain new cases,
record how they turned out. Built on neocortex's `CbrRecordStore`. See the
[consumer guide](../docs/guides/consumer-guide.md#cbr-memory--case-based-reasoning-agents-that-learn-from-past-cases).

| Module | Use |
|---|---|
| `casehub-langchain4j-cbr-memory-core` | Plain Java: `CaseMemory`, `CaseMemoryContentRetriever` |
| `casehub-langchain4j-cbr-memory` | Quarkus beans (`CaseMemory`, `@Identifier("caseMemory")` retriever) |
| `casehub-langchain4j-cbr-memory-spring` | Spring Boot auto-configuration (`caseMemoryRetriever`) |

## Why this module exists

**Different category** (expansion policy D8): LangChain4j's `ChatMemoryStore` persists what was said;
case-based reasoning is experience — similarity-weighted retrieval of past cases, reuse of their
solutions, and an outcome feedback loop that adjusts each case's confidence. LangChain4j has no such
memory; this module brings CaseHub's (neocortex) to LangChain4j applications through the retrieval
API they already use.
