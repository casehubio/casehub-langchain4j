# NLP Templates — Design

**Issue:** #37 (epic #35) · **Chapter:** C31 · **Date:** 2026-12-02

## Intent

LangChain4j gets structured data out of a model through JSON mode or constrained decoding: the
model writes JSON, which neither humans nor other agents read naturally. platform's template
registry (`casehub-platform-template-registry*`) offers a different contract: templates such as
`I approve the transfer of ${amount} to account ${account}` work both ways — *render* values into a
grammatical sentence, and *extract* values back out of prose, tolerating inflection and phrasing
variation (NLP lemma matching) and, optionally, novel phrasings (an LLM classifies them once and
the registry learns them, platform #971). This module brings that contract to LangChain4j: agents
answer in natural language and the application still receives a typed object.

Roadmap fit (#32, #35): community module; D8 — different category (prose ⇄ structure through
templates, not JSON mode).

## Goals

- **Extraction, two layers:** a plain `TemplateExtractor` / `TemplateAnswers` (text →
  `Matched` / `NearMiss` / `Unmatched`, and text → typed record), and on top of it a
  `TemplateOutputGuardrail<T>` on an AI service method returning `String`: it lets an answer through
  only when it matches a template and binds to `T`, and reprompts with the expected sentence forms
  otherwise. After the call, `answers.bind(namespace, text, T.class)` yields the record.
- **Rendering:** an explicit `TemplateRenderer` (`namespace, template, values` → sentence).
- **Schema text:** `TemplateSchemas.describe(namespace[, templates])` → a paragraph the developer
  puts into a system message so the model knows the expected forms up front.
- **All three matching tiers** of the issue: regex + NLP structural (platform's
  `NlpTemplateRegistry`), and the adaptive LLM tier (`AdaptiveTemplateRegistry`) as an opt-in.
- Quarkus and Spring Boot wiring; plain Java usable without either.

## Non-goals

- **`QueryTransformer`** — the issue lists it without a scenario; asked on #37
  (issuecomment-7368964730). Later PR once answered.
- **`PromptTemplateFactory` SPI rendering** — replaced by the explicit renderer; reasons posted on
  #37 (issuecomment-7367103915). An opt-in SPI adapter (separate artifact, `{{template:ns/name}}`
  marker, delegating to the default factory otherwise) may come later on request.
- **`ContentInjector` schema injection** — `ContentInjector` is only called by
  `DefaultRetrievalAugmentor` (verified in LC4j 1.19), so it reaches the model only for RAG users and
  replaces the application's single injector. Schema goes through `TemplateSchemas` text instead; a
  decorator for RAG users may come later.
- Authoring/editing templates at runtime, JPA-backed corpora (`template-registry-jpa`), MCP schema
  endpoint — platform features used directly if needed.
- Streaming AI services (output guardrails in LC4j apply to complete responses).

## Anti-goals

- **Never replace anything globally or silently.** No SPI on the classpath that changes how the
  application's other prompts render; no guardrail attached to AI services the developer did not
  annotate/configure.
- **Never guess a value.** A field that does not convert to the record component's type is a failed
  extraction (reprompt), never a default or a partially filled record.
- **No LLM calls unless opted in.** Without `adaptive.enabled=true` nothing in this module calls a
  model.

## Constraints

- LangChain4j 1.19.0, Quarkus 3.39.3, Spring Boot 4.1.1, casehub `${version.io.casehub}`
  (0.4-SNAPSHOT); three-module pattern `template-core`, `template`, `template-spring`; artifact IDs
  `casehub-langchain4j-template-core|template|template-spring`; package root
  `io.casehub.langchain4j.template`; BOM and root dependencyManagement entries.
- `template-core` depends on `casehub-platform-template-registry-api` (types, `CorpusLoader`),
  `casehub-platform-template-registry` (`NlpTemplateRegistry`, `LanguageFamilyRegistry`,
  `CompositeNlpTokenizerFactory`), `casehub-platform-template-registry-nlp-svo`
  (`OpenNlpTokenizerFactory`, `SvoMatchingStrategy`, English models) and, for the adaptive tier,
  `casehub-platform-template-registry-llm` (`AdaptiveTemplateRegistry`, `LlmAdaptiveFallback`,
  `ClassificationCache`, `LlmVariationSeeder`). platform's LC4j version is 1.19.0, same as ours.
- `casehub-platform-template-registry` brings `quarkus-arc` and `casehub-mcp-api` transitively. In
  Spring they are inert jars (platform's CDI beans are never started); documented. Excluding them is
  left to the builder if it does not break `NlpTemplateRegistry`.
- Template variables are typed only as `string` or `enum` by platform (`VariableConstraint`);
  extracted fields arrive as `Map<String, String>`. Typing happens in this module's record binding.
- Corpus files in platform's format (`namespace`, `language`, `templates.<name>.patterns`,
  `variables`), loaded with platform's `CorpusLoader`.

## Approaches

**How the developer receives extracted data** (decided in conversation):

| | Approach | Trade-off |
|---|---|---|
| A | Guardrail returns a typed record as the AI service result | Most natural for LC4j users; needs a base layer anyway |
| B | Explicit `extractor.extract(text)` | Works anywhere, more code for the developer |
| **C (chosen)** | B as the base, A on top | Both uses; A is thin over B |

**How the typed object leaves the AI service** (decided after the builder check found that A
cannot return the record in LC4j 1.19):

| | Approach | Trade-off |
|---|---|---|
| **A (chosen)** | Method returns `String`; guardrail enforces the form (reprompts); `answers.bind(..)` gives the record | No JSON mode, sealed interfaces work, same on plain/Spring/Quarkus; one extra line |
| B | Method returns the exact record; JSON format instructions switched off | Only possible on Quarkus; no sealed alternatives |

Verified in LC4j 1.19 (`DefaultAiServices`, `TypeUtils`, probe): a non-`String` return type makes
LC4j append "answer strictly in the following JSON format" (or set a JSON-schema response format);
a sealed-interface return type fails with `IllegalConfigurationException` before the model is
called; a guardrail's `successfulResult` is returned only when its class *equals* the declared raw
return type.

**How rendering is exposed** (decided after checking LC4j 1.19):

| | Approach | Trade-off |
|---|---|---|
| **A (chosen)** | Explicit `TemplateRenderer.render(ns, template, values)` | Same on Quarkus/Spring/plain; nothing global |
| B | A + opt-in `PromptTemplateFactory` adapter | `PromptTemplate` holds the factory in a `static final` field picked by `ServiceLoader` at class init — JVM-wide, invisible to CDI/Spring (static holder needed), first-on-classpath wins; quarkus-langchain4j renders `@UserMessage` with Qute so it would not fire there |
| C | SPI only (as in the issue) | All of B's problems, no explicit path |

**How the expected forms reach the model** (decided):

| | Approach | Trade-off |
|---|---|---|
| **A (chosen)** | `TemplateSchemas.describe(..)` text in the system message; reprompt carries it too | Works without RAG |
| B | `ContentInjector` decorator | Only with `DefaultRetrievalAugmentor` |
| C | Both | More surface now |

**Adaptive tier** (decided): include now, opt-in, off by default.

## What was decided

### Core API (`template-core`)

- **`TemplateExtractor`** — `TemplateMatch extract(String namespace, String text)` over a
  `UnifiedTemplateRegistry`. Returns platform's sealed `TemplateMatch` unchanged (`Matched`,
  `NearMiss`, `Unmatched`). Text handling *(my call)*: try the whole trimmed text first; if it is
  not `Matched` (platform returns `NearMiss` for a wrapped correct sentence, not `Unmatched`), try
  each sentence in order (simple sentence split on `.`, `!`, `?` followed by whitespace, and on line
  breaks) and return the first `Matched`; if none matched, return the first `NearMiss` seen (whole
  text first), else `Unmatched(text)`. Models wrap the answer in a polite sentence; a verbatim
  whole-text requirement would reprompt constantly.
  An unknown namespace is a developer error *(my call)*: platform's `IllegalArgumentException`
  propagates — never `Unmatched`, which would burn the retry budget on reprompts with an empty
  schema.
- **`TemplateRenderer`** — `String render(String namespace, String template, Map<String, ?> values)`
  → `registry.generate(namespace, template, stringValues)`; values converted with `String.valueOf`
  (`BigDecimal` with `toPlainString`, enums by `name()`); `null` values omitted. Also
  `String render(String namespace, Record value)` for a record annotated `@Template` (component
  names → variables), the inverse of extraction. Unknown namespace/template → platform's exception
  propagates (developer error, not a model error).
- **`TemplateSchemas`** — `String describe(String namespace)` and
  `String describe(String namespace, Collection<String> templates)`. Builds from
  `registry.schemas(namespace)`: one line per template using its first pattern, then its variables
  with enum values when constrained, e.g.

  ```
  Answer with exactly one of these sentences, filling in the placeholders:
  - "I approve the transfer of ${amount} to account ${account}"
  - "I reject the transfer because ${reason}"
  ```

  (wording left to the builder; must name every placeholder and list enum values).
- **`@Template("name")`** — on a record: the record is the typed form of that template; record
  component names equal template variable names.
- **`TemplateBinder<T>`** — binds a `Matched` to `T`:
  - `T` is either a record annotated `@Template`, or a sealed interface whose permitted subclasses
    are all `@Template` records (one record per template).
  - Construction validates the type: every record annotated, template names unique, component types
    supported. Supported component types: `String`, `enum` (by `name()`, case-insensitive),
    `int/long/double/boolean` and boxed forms, `BigDecimal`, `BigInteger`. Anything else → error at
    construction.
  - Validation against the namespace happens on first use (corpus may load after construction):
    each mapped template must exist; every required template variable must have a component; a
    component with no template variable → error. An optional variable mapped to a primitive → error.
    These are `IllegalStateException`s (developer errors), not reprompts.
  - Binding: numbers parsed leniently for prose *(my call)*: strip surrounding whitespace, currency
    symbols (`£$€`), thousands separators `,` and `_`; no `k`/`million` scaling. A value that still
    does not parse, or an enum value not among the constants → `BindingFailure(field, value,
    expectedType)`.
  - A `Matched` for a template with no mapped record → treated as unmatched for this binder.
- **`TemplateAnswers`** — `<T> T bind(String namespace, String text, Class<T> type)`: extract +
  bind; throws `TemplateExtractionException` (carrying the `TemplateMatch` or `BindingFailure`) when
  the text does not yield a `T`. Also `<T> Optional<T> tryBind(..)`. Binders are cached per type.
  This is how the developer gets the record after a guarded AI service call:

  ```java
  String answer = assistant.decide(request);          // @OutputGuardrails(DecisionGuardrail.class)
  Decision d = answers.bind("payments", answer, Decision.class);   // cannot fail after the guardrail
  ```

- **`TemplateOutputGuardrail<T> implements OutputGuardrail`** —
  `TemplateOutputGuardrail(TemplateAnswers answers, TemplateSchemas schemas, String namespace,
  Class<T> type)`. Subclassed by the developer or instantiated and passed to
  `AiServices.builder(..).outputGuardrails(..)`. The guarded AI service method returns `String`
  (or `Result<String>`).
  - `validate(AiMessage)`: extract over the response text →
    - `Matched` + successful bind → `success()`: the model's prose goes back unchanged; binding it
      again with `TemplateAnswers` is guaranteed to succeed (same registry, same binder).
    - `NearMiss` → `reprompt("…near miss…", "Your answer was close to the expected form. Answer
      exactly as: <suggestedFormat>")`.
    - `Unmatched` or unmapped template → `reprompt(.., "Your answer did not match any expected form.
      " + schemas.describe(namespace, mappedTemplates))`.
    - `BindingFailure` → `reprompt(.., "The value '<value>' for <field> is not a valid <type>. " +
      describe(...))`.
  - Retries are LC4j's guardrail retry budget; when exhausted LC4j throws its
    `OutputGuardrailException` — documented, not caught.
  - Reprompt messages are fixed English strings, overridable via protected methods.
  - A non-`String` return type on the guarded method switches LC4j to JSON format instructions;
    documented as a misuse. The adaptive tier can learn a phrasing between the guardrail and
    `bind` only towards *more* matches, so the guarantee holds.

### Registry construction

- **`TemplateRegistries`** (plain Java factory):
  - `UnifiedTemplateRegistry nlp(double scoreThreshold)` — `NlpTemplateRegistry` with
    `OpenNlpTokenizerFactory` and `SvoMatchingStrategy` (single family → all tokenizer languages map
    to it, as platform's `TemplateRegistryBeans` does).
  - `UnifiedTemplateRegistry adaptive(double scoreThreshold, AdaptiveOptions options)` —
    `AdaptiveTemplateRegistry` with `LlmAdaptiveFallback(chatModel)`, `confidenceThreshold`,
    `ClassificationCache(positiveTtl, negativeTtl, maxEntries)`; `AdaptiveOptions` record carries
    `ChatModel chatModel`, `double confidenceThreshold`, `Duration positiveTtl`,
    `Duration negativeTtl`, `int maxEntries` (seeding is the `adaptive.seed-variations` flag, not an
    option). Both builders also take `NlpComponents` (tokenizers, language families, strategies,
    optional `MessageFormatResolver` for `message-format` templates); the Quarkus adaptive registry is
    built from the same CDI parts as platform's.
  - `List<TemplateNamespace> readCorpus(List<String> paths)` + `register(registry, namespaces)`
    (implemented split of the planned `loadCorpus`, so Quarkus can re-read namespaces for seeding) — `classpath:` or filesystem
    file/directory entries via `CorpusLoader`, `replaceOrRegister` each namespace; a missing
    classpath resource or path → startup failure *(my call; platform only warns, but a missing
    corpus here means every extraction fails)*.
  - `void seedVariations(UnifiedTemplateRegistry, ChatModel)` — for every loaded namespace,
    `LlmVariationSeeder` expands its patterns and the expanded namespace is re-registered with
    `replaceOrRegister` (platform's `VariationSeedingService.seedAndRegister` uses `register`, which
    throws for a loaded namespace). Runs once at startup, right after corpus load, so wiping the
    namespace's classification cache and variation store is harmless. One LLM call per pattern;
    documented cost.
  - Adaptive defaults *(my call; platform defines none)*: `confidenceThreshold` 0.8, positive TTL
    24 h, negative TTL 1 h, `maxEntries` 10 000.

### Framework wiring

Classpath activation provides the registry and the core beans; it never attaches a guardrail to an
AI service and never inserts schema text into prompts.

- **Quarkus (`template`)**:
  - Without adaptive: platform's `template-registry` already produces `UnifiedTemplateRegistry`
    (`TemplateRegistryBeans`) and loads `casehub.template.corpus-paths` at startup
    (`CorpusRegistrar`). This module consumes that bean and produces `TemplateExtractor`,
    `TemplateRenderer`, `TemplateSchemas` (`@ApplicationScoped`).
  - With `casehub.langchain4j.template.adaptive.enabled=true`: this module produces an
    `AdaptiveTemplateRegistry` that takes precedence over platform's bean (mechanism left to the
    builder: e.g. build-time `@IfBuildProperty` + `@Alternative @Priority`), using the `@Default`
    `ChatModel` bean *(my call: the module does not depend on quarkus-langchain4j, like
    `simulation`, so it cannot reference `@ModelName`; `adaptive.chat-model` is Spring-only)*.
    platform's `CorpusRegistrar` loads the corpus into it; with `seed-variations=true` this module
    seeds in a `StartupEvent` observer ordered after `CorpusRegistrar`.
  - At startup this module checks every `casehub.template.corpus-paths` entry resolves and fails
    otherwise *(my call: same rule as Spring; platform's registrar only warns)*.
  - No quarkus-langchain4j dependency (none of its releases matches LC4j 1.19.0 + Quarkus 3.39.3).
    For quarkus-langchain4j users, guardrail subclasses are CDI beans injecting `TemplateAnswers` /
    `TemplateSchemas`; documented in the guide, not tested here. Tests use the plain
    `AiServices` builder with CDI-injected beans.
- **Spring Boot (`template-spring`)**: `TemplateAutoConfiguration` builds the registry with
  `TemplateRegistries` (NLP, or adaptive when enabled with the `ChatModel` bean named by
  `adaptive.chat-model`, else the single `ChatModel` bean; missing/ambiguous → startup failure
  naming the property), loads `casehub.langchain4j.template.corpus-paths`, and exposes the registry
  and the three core beans, each `@ConditionalOnMissingBean`. Guardrails are attached with
  `AiServices.builder(..).outputGuardrails(..)` or whatever the LC4j Spring starter supports for
  `@AiService` (to be verified by the builder; the guide shows the builder path).
- Spring tenancy/CRAG/tracking decorators do not apply (no `ContentRetriever` here).

### Configuration

| Property | Default | Where |
|---|---|---|
| `casehub.template.corpus-paths` | — | Quarkus (platform's key, unchanged) |
| `casehub.template.score-threshold` | `0.5` | Quarkus (platform's key) |
| `casehub.langchain4j.template.corpus-paths` | — | Spring |
| `casehub.langchain4j.template.score-threshold` | `0.5` | Spring |
| `casehub.langchain4j.template.adaptive.enabled` | `false` | both (Quarkus: build time) |
| `casehub.langchain4j.template.adaptive.chat-model` | the single `ChatModel` bean | Spring |
| `casehub.langchain4j.template.adaptive.confidence-threshold` | `0.8` | both |
| `casehub.langchain4j.template.adaptive.seed-variations` | `false` | both |
| `casehub.langchain4j.template.adaptive.cache.positive-ttl` / `negative-ttl` / `max-entries` | `24h` / `1h` / `10000` | both |

No corpus configured → the beans exist, WARN once at startup; extracting against a namespace that
was never loaded throws (unknown namespace, see `TemplateExtractor`).

### Deliverables beyond code

- Consumer guide section: templates vs JSON mode, corpus format, typed records and sealed
  interfaces, guardrail wiring on Quarkus/Spring/plain, schema text in the system message,
  rendering, the adaptive tier and its cost, known limits.
- Offline example in `examples` with its test: a guarded AI service returning `String` over a
  `payments` corpus, bound to a sealed `Decision` (`Approve` / `Reject`) with `TemplateAnswers`;
  the chat model is our simulation module's replay model (#41) — one turn matched directly, one
  turn reprompted after an off-form answer. The adaptive
  tier is tested with a replayed `ChatModel` too (no network).
- `template-core/README.md` with "Why this module exists" (D8); ARC42 C31 entry (container now
  "TemplateRenderer + extraction OutputGuardrail", not `PromptTemplateFactory`); BOM entries.

## Left to the builder

- Class internals, logging wording, schema/reprompt wording within the rules above, package layout.
- The Quarkus precedence mechanism for the adaptive registry, as long as an application without
  `adaptive.enabled` gets platform's registry unchanged.
- Whether `quarkus-arc` / `casehub-mcp-api` can be excluded from the Spring module.
- Test structure following existing modules (core unit tests with real `NlpTemplateRegistry` and a
  test corpus, `@QuarkusTest`, `ApplicationContextRunner`).

## Known limits (to document)

- English only out of the box (platform's SVO strategy and English OpenNLP models; French models are
  on the classpath via platform but not wired here).
- One answer → one record: a response stating two decisions yields the first sentence matching one
  of the expected templates.
- Extracted values are strings typed by the record; no unit scaling (`5k` is a binding failure that
  reprompts).
- The adaptive tier calls the model for every phrasing the first two tiers miss (cached afterwards);
  `seed-variations` costs one call per pattern at startup.
- platform's #981 (production readiness) is open; the registry API may change and this module
  follows.
