# casehub-langchain4j-template

NLP templates for LangChain4j: AI services answer in natural language, the application gets a typed
record; templates also render values into sentences. Built on platform's template registry. See the
[consumer guide](../docs/guides/consumer-guide.md#template--natural-language-answers-typed-results).

| Module | Use |
|---|---|
| `casehub-langchain4j-template-core` | Plain Java: `TemplateAnswers`, `TemplateOutputGuardrail`, `TemplateRenderer`, `TemplateSchemas`, `TemplateRegistries` |
| `casehub-langchain4j-template` | Quarkus beans over platform's registry bean; opt-in adaptive registry |
| `casehub-langchain4j-template-spring` | Spring Boot auto-configuration |

## Why this module exists

**Different category** (expansion policy D8): LangChain4j gets structured output through JSON mode or
constrained decoding, so the model writes JSON that people and other agents do not read naturally.
Templates keep the answer in prose and still parse it mechanically — tolerating wrappers, inflection
and, with the adaptive tier, new phrasings — and reprompt with the expected sentences when the answer
fits none. LangChain4j has nothing like it; this module brings CaseHub's template registry to
LangChain4j applications.
