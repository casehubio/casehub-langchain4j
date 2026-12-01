# casehub-langchain4j-simulation

Deterministic, corpus-driven tests for LangChain4j AI services: `replay` answers model calls from a
CaseHub platform simulation corpus, `capture` records real traffic into that corpus. See the
[consumer guide](../docs/guides/consumer-guide.md#simulation--deterministic-corpus-driven-tests-for-ai-services).

| Module | Use |
|---|---|
| `casehub-langchain4j-simulation-core` | Plain Java: `SimulatedChatModel.builder()`, `CapturingChatModelListener.toFile(...)` |
| `casehub-langchain4j-simulation` | Quarkus wiring, driven by `casehub.langchain4j.simulation.mode` |
| `casehub-langchain4j-simulation-spring` | Spring Boot auto-configuration, same properties |

## Why this module exists

**Different category** (expansion policy D8): this is testing infrastructure, not an LLM capability.
LangChain4j has no simulation framework — tests mock `ChatModel` by hand. This module gives them
versioned prompt→response corpora, capture of real traffic and exact replay in CI (multi-turn
conversations and tool calls included), on the same simulation runtime CaseHub uses.
