# NLP Templates Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prose ⇄ structure for LangChain4j through platform's template registry: extract typed records from a model's natural-language answer (guardrail enforces the form, reprompts otherwise), render values into sentences, and publish the expected forms as prompt text — with the adaptive LLM tier as an opt-in.

**Architecture:** `template-core` wraps a `UnifiedTemplateRegistry` (platform's `NlpTemplateRegistry`, or `AdaptiveTemplateRegistry` when enabled) in four plain-Java types — `TemplateExtractor`, `TemplateAnswers` (+ `TemplateBinder`, `@Template`), `TemplateRenderer`, `TemplateSchemas` — plus `TemplateOutputGuardrail<T>` for `String`-returning AI service methods, and `TemplateRegistries` to build/load/seed registries. `template` (Quarkus) consumes platform's registry bean (replacing it only when adaptive is on); `template-spring` builds the registry itself.

**Tech Stack:** Java 21, LangChain4j 1.19.0, Quarkus 3.39.3, Spring Boot 4.1.1, platform `casehub-platform-template-registry-api|template-registry|template-registry-nlp-svo|template-registry-llm` 0.4-SNAPSHOT.

**Spec:** `docs/superpowers/specs/2026-12-02-nlp-templates-design.md`

## Global Constraints

- Modules `template-core`, `template`, `template-spring`; artifact IDs `casehub-langchain4j-template-core|template|template-spring`; package root `io.casehub.langchain4j.template` (Quarkus `.quarkus`, Spring `.spring`); all three in the BOM and root `dependencyManagement`, plus the four platform artifacts at `${version.io.casehub}`.
- Nothing global: no `PromptTemplateFactory` SPI, no `ContentInjector`, no guardrail attached automatically, no schema text inserted automatically.
- No LLM call unless `casehub.langchain4j.template.adaptive.enabled=true`.
- Never guess a value: a field that does not convert → binding failure (reprompt in the guardrail, exception in `TemplateAnswers.bind`), never a default.
- Unknown namespace → platform's `IllegalArgumentException` propagates (never `Unmatched`).
- Developer errors (bad record type, template/variable mismatch) → `IllegalStateException`, not reprompts.
- Guarded AI service methods return `String` (or `Result<String>`).
- Properties: Quarkus reuses platform's `casehub.template.corpus-paths` and `casehub.template.score-threshold` (`0.5`); Spring `casehub.langchain4j.template.corpus-paths`, `.score-threshold` (`0.5`), `.adaptive.chat-model`; both `casehub.langchain4j.template.adaptive.enabled` (`false`; Quarkus build-time), `.adaptive.confidence-threshold` (`0.8`), `.adaptive.seed-variations` (`false`), `.adaptive.cache.positive-ttl` (`24h`), `.adaptive.cache.negative-ttl` (`1h`), `.adaptive.cache.max-entries` (`10000`).
- Missing configured corpus path/resource → startup failure (both frameworks); no corpus configured → WARN once, beans exist.
- No quarkus-langchain4j dependency anywhere.
- Commits: `Refs #37` (last commit `Closes #37`), end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`; stage by explicit path, never local tool files.

## Review Focus

1. Model wraps the correct sentence in politeness ("Sure! I approve the transfer of 5000 to account GB82-WEST-1234. Let me know…") → `Matched`, not a reprompt (Task 1 `politeWrapper_matchesSentence`).
2. Prose number with currency and thousands separator ("£5,000") into a `BigDecimal` component → `5000` (Task 2 `bind_currencyAndSeparators`); "5k" → binding failure, never 5 or 5000 (Task 2 `bind_kSuffix_fails`).
3. Model never produces the form → after LC4j's retry budget the call fails with `OutputGuardrailException`, not a half-filled record (Task 4 `neverMatches_failsAfterRetries`).
4. Answer matches a template of the namespace that has no record in the sealed type → reprompt listing only the mapped templates (Task 4 `unmappedTemplate_reprompts_withMappedFormsOnly`).
5. Quarkus app with platform on the classpath and adaptive off → platform's own `NlpTemplateRegistry` is the injected registry, unchanged (Task 6 `adaptiveOff_usesPlatformRegistry`).

---

### Task 1: Module, registry construction, corpus loading, extractor

**Files:**
- Create: `template-core/pom.xml`; `template-core/src/main/java/io/casehub/langchain4j/template/TemplateRegistries.java`, `TemplateExtractor.java`; `template-core/src/test/resources/corpus/payments.corpus.yaml`
- Modify: `pom.xml` (module `template-core`; dependencyManagement for the four platform artifacts and the three own artifacts), `bom/pom.xml`
- Test: `template-core/src/test/java/io/casehub/langchain4j/template/TemplateRegistriesTest.java`, `TemplateExtractorTest.java`

**Interfaces:**
- Produces:
  - `final class TemplateRegistries` (static methods):
    - `UnifiedTemplateRegistry nlp(double scoreThreshold)` — `new NlpTemplateRegistry(new CompositeNlpTokenizerFactory(List.of(new OpenNlpTokenizerFactory())), familyRegistry, Map.of(svo.familyId(), svo), scoreThreshold)` with `familyRegistry` registering every `supportedLanguages()` language to the SVO family (as platform's `TemplateRegistryBeans` does for a single strategy).
    - `List<TemplateNamespace> readCorpus(List<String> paths)` — `classpath:` prefix → `CorpusLoader.loadNamespace(InputStream)`; else file → `loadNamespace(Path)`, directory → `loadDirectory(Path)`; blank entries skipped; a missing resource/path → `IllegalStateException` naming it.
    - `void register(UnifiedTemplateRegistry registry, List<TemplateNamespace> namespaces)` — `replaceOrRegister` each.
  - `final class TemplateExtractor` — `TemplateExtractor(UnifiedTemplateRegistry registry)`; `TemplateMatch extract(String namespace, String text)`; `UnifiedTemplateRegistry registry()`.
    Algorithm (spec): whole trimmed text → if `Matched` return; else split into sentences (regex `(?<=[.!?])\s+|\R+`, trimmed, non-blank) and return the first `Matched`; else the first `NearMiss` seen (whole-text result first), else `new Unmatched(text)`.
- Test corpus `payments.corpus.yaml` (used by every later task):
  ```yaml
  namespace: payments
  language: en
  templates:
    approve-transfer:
      patterns: ["I approve the transfer of ${amount} to account ${account}"]
      variables: {amount: {type: string}, account: {type: string}}
    reject-transfer:
      patterns: ["I reject the transfer because ${reason}"]
      variables: {reason: {type: string}}
    set-priority:
      patterns: ["Set the priority to ${level}"]
      variables: {level: {type: enum, values: [LOW, HIGH]}}
  ```

- [ ] **Step 1: Write the failing tests**
  - `TemplateRegistriesTest`:
    - `readCorpus_classpath_registersNamespace`: `register(nlp(0.5), readCorpus(List.of("classpath:corpus/payments.corpus.yaml")))` → `registry.namespaces()` contains `"payments"`.
    - `readCorpus_directory_loadsAll` (copy the file into a `@TempDir`).
    - `readCorpus_missingClasspath_fails`: message contains `corpus/nope.yaml`.
    - `readCorpus_missingPath_fails`.
  - `TemplateExtractorTest` (registry from the test corpus):
    - `exactSentence_matched`: `"I approve the transfer of 5000 to account GB82-WEST-1234"` → `Matched` with `templateName "approve-transfer"`, fields `{amount: "5000", account: "GB82-WEST-1234"}`.
    - `politeWrapper_matchesSentence` (Review Focus 1): `"Sure! I approve the transfer of 5000 to account GB82-WEST-1234. Let me know if you need anything else."` → same `Matched`.
    - `multiline_matchesLine`: answer with the sentence on its own second line → `Matched`.
    - `unrelated_unmatched`: `"The weather is nice today."` → `Unmatched` whose `input` is the original text.
    - `unknownNamespace_throws`: `extract("nope", "…")` → `IllegalArgumentException`.
    - `inflection_matched`: `"I approved the transfer of 5000 to account GB82-WEST-1234"` → `Matched` (NLP tier). *If platform's SVO strategy does not match this inflection, ledger a ruling with the phrasing it does accept and use that — the test pins "the NLP tier is active", not one phrasing.*

- [ ] **Step 2: Run** `mvn -q test -pl template-core -am` — Expected: compilation failure.

- [ ] **Step 3: Implement** the pom (deps `langchain4j-core`, the four platform artifacts, `jboss-logging`; exclude `quarkus-arc`/`casehub-mcp-api` only if tests stay green — ledger either way), `TemplateRegistries` (Task-1 methods), `TemplateExtractor`, the test corpus.

- [ ] **Step 4: Run** — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#37): template-core registry construction, corpus loading and extractor`.

### Task 2: Typed records — `@Template`, binder, `TemplateAnswers`

**Files:**
- Create: `template-core/src/main/java/io/casehub/langchain4j/template/Template.java`, `TemplateBinder.java`, `BindingFailure.java`, `TemplateAnswers.java`, `TemplateExtractionException.java`
- Test: `template-core/src/test/java/io/casehub/langchain4j/template/TemplateBinderTest.java`, `TemplateAnswersTest.java`

**Interfaces:**
- Consumes: `TemplateExtractor`, test corpus.
- Produces:
  - `@Retention(RUNTIME) @Target(TYPE) @interface Template { String value(); }`
  - `record BindingFailure(String template, String field, String value, String expectedType)`
  - `final class TemplateBinder<T>` — `static <T> TemplateBinder<T> of(Class<T> type)` (validates the type: a `@Template` record, or a sealed interface whose permitted subclasses are all `@Template` records; unique template names; component types in {`String`, enum, `int`, `long`, `double`, `boolean` + boxed, `BigDecimal`, `BigInteger`} → else `IllegalStateException`);
    `Set<String> templates()`;
    `void validateAgainst(UnifiedTemplateRegistry registry, String namespace)` (once per namespace: each template exists in `registry.schemas(namespace)`; every required variable has a component; no component without a variable; an optional variable on a primitive → `IllegalStateException`);
    `Binding<T> bind(TemplateMatch.Matched match)` where `sealed interface Binding<T>` = `Bound<T>(T value)` | `Failed<T>(BindingFailure failure)` | `NotMapped<T>()`.
    Number parsing: trim; strip `£ $ €`, `,` and `_`; `new BigDecimal(..)` then exact conversion (`intValueExact` etc.); no suffix scaling. Enum by `name()`, case-insensitive. Boolean: `true`/`false`/`yes`/`no` case-insensitive. A missing optional variable → `null` for reference components.
  - `class TemplateExtractionException extends RuntimeException` — `TemplateMatch match()`, `Optional<BindingFailure> failure()`.
  - `final class TemplateAnswers` — `TemplateAnswers(TemplateExtractor extractor)`; `<T> T bind(String namespace, String text, Class<T> type)` (throws `TemplateExtractionException` on `NearMiss`/`Unmatched`/`NotMapped`/`Failed`); `<T> Optional<T> tryBind(String namespace, String text, Class<T> type)`; `<T> TemplateBinder<T> binder(Class<T> type)` (cached per class); `TemplateExtractor extractor()`.

- [ ] **Step 1: Write the failing tests** — test types in the test package: `@Template("approve-transfer") record Approve(BigDecimal amount, String account) implements Decision`, `@Template("reject-transfer") record Reject(String reason) implements Decision`, `sealed interface Decision permits Approve, Reject`, `@Template("set-priority") record Priority(Level level)` with `enum Level { LOW, HIGH }`.
  - `TemplateBinderTest`:
    - `sealed_bindsEachVariant`: approve sentence → `Bound(Approve(5000, "GB82-WEST-1234"))`; reject sentence → `Bound(Reject("the limit is exceeded"))`.
    - `bind_currencyAndSeparators` (Review Focus 2): amount `"£5,000"` → `new BigDecimal("5000")`.
    - `bind_kSuffix_fails` (Review Focus 2): amount `"5k"` → `Failed(BindingFailure("approve-transfer", "amount", "5k", "BigDecimal"))`.
    - `enum_caseInsensitive`: `"Set the priority to high"` → `Priority(HIGH)`; `"…to urgent"` → `Failed` (or not `Matched` by platform's enum constraint — assert "no `Bound`").
    - `unmappedTemplate_notMapped`: `TemplateBinder.of(Approve.class)` given a `reject-transfer` match → `NotMapped`.
    - `invalidTypes_rejected`: unannotated record; sealed interface with an unannotated permit; record with a `List<String>` component; two records with the same template → each `IllegalStateException`.
    - `validateAgainst_mismatches`: record `@Template("approve-transfer") record Wrong(BigDecimal amount)` (missing `account`) → `IllegalStateException` naming `account`; `@Template("nope")` → naming `nope`.
  - `TemplateAnswersTest`:
    - `bind_returnsRecord` (polite-wrapped approve sentence → `Approve`).
    - `bind_unmatched_throwsWithMatch`: `TemplateExtractionException.match()` is `Unmatched`.
    - `tryBind_emptyOnFailure`.

- [ ] **Step 2: Run** `mvn -q test -pl template-core -Dtest='TemplateBinderTest,TemplateAnswersTest'` — Expected: compilation failure.

- [ ] **Step 3: Implement** the five types.

- [ ] **Step 4: Run** `mvn -q test -pl template-core` — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#37): bind template matches to typed records`.

### Task 3: Rendering and schema text

**Files:**
- Create: `template-core/src/main/java/io/casehub/langchain4j/template/TemplateRenderer.java`, `TemplateSchemas.java`
- Test: `template-core/src/test/java/io/casehub/langchain4j/template/TemplateRendererTest.java`, `TemplateSchemasTest.java`

**Interfaces:**
- Consumes: registry, `@Template`, test types from Task 2.
- Produces:
  - `final class TemplateRenderer` — `TemplateRenderer(UnifiedTemplateRegistry registry)`; `String render(String namespace, String template, Map<String, ?> values)` (`BigDecimal` → `toPlainString()`, enum → `name()`, others `String.valueOf`; `null` values omitted) → `registry.generate(..)`; `String render(String namespace, Record value)` (template from `@Template`, components → values; unannotated → `IllegalArgumentException`).
  - `final class TemplateSchemas` — `TemplateSchemas(UnifiedTemplateRegistry registry)`; `String describe(String namespace)`; `String describe(String namespace, Collection<String> templates)`. Text: first line `Answer with exactly one of these sentences, filling in the placeholders:` then one line per template `- "<first pattern>"`, followed by ` (<var>: one of A, B)` for each enum variable. Templates in registry order; unknown names in the collection → `IllegalArgumentException`.

- [ ] **Step 1: Write the failing tests**
  - `TemplateRendererTest`:
    - `render_map`: `render("payments", "approve-transfer", Map.of("amount", new BigDecimal("5000.00"), "account", "GB82"))` contains `"5000.00"` and `"GB82"` and starts with `"I approve the transfer of"`.
    - `render_record`: `render("payments", new Approve(new BigDecimal("5000"), "GB82"))` equals the map form.
    - `roundTrip`: rendering an `Approve` and binding the result with `TemplateAnswers` yields an equal record.
    - `unknownTemplate_throws`.
  - `TemplateSchemasTest`:
    - `describe_listsAllTemplates`: contains the three patterns and `level: one of LOW, HIGH`.
    - `describe_subset_onlyThose`: `describe("payments", List.of("approve-transfer"))` contains the approve pattern and not `reject`.
    - `describe_unknownTemplate_throws`.

- [ ] **Step 2: Run** `mvn -q test -pl template-core -Dtest='TemplateRendererTest,TemplateSchemasTest'` — Expected: compilation failure.

- [ ] **Step 3: Implement** both types.

- [ ] **Step 4: Run** `mvn -q test -pl template-core` — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#37): template rendering and schema text`.

### Task 4: The output guardrail

**Files:**
- Create: `template-core/src/main/java/io/casehub/langchain4j/template/TemplateOutputGuardrail.java`
- Test: `template-core/src/test/java/io/casehub/langchain4j/template/TemplateOutputGuardrailTest.java`, `ScriptedChatModel.java` (test helper: a `ChatModel` answering from a queue and recording every `ChatRequest`)

**Interfaces:**
- Consumes: `TemplateAnswers`, `TemplateBinder`, `TemplateSchemas`.
- Produces: `class TemplateOutputGuardrail<T> implements OutputGuardrail` — `TemplateOutputGuardrail(TemplateAnswers answers, TemplateSchemas schemas, String namespace, Class<T> type)`; `OutputGuardrailResult validate(AiMessage responseFromLLM)`:
  - binder validated against the namespace on first call;
  - `Matched` + `Bound` → `success()`;
  - `NearMiss` → `reprompt("Near miss", nearMissPrompt(nearMiss))`;
  - `Unmatched` or `NotMapped` → `reprompt("No template matched", unmatchedPrompt(schemas.describe(namespace, binder.templates())))`;
  - `Failed` → `reprompt("Binding failed", bindingFailedPrompt(failure, describe(..)))`.
  - `protected String nearMissPrompt(NearMiss)` = `"Your answer was close to the expected form. Answer exactly as: " + suggestedFormat`; `protected String unmatchedPrompt(String schema)` = `"Your answer did not match any expected form. " + schema`; `protected String bindingFailedPrompt(BindingFailure f, String schema)` = `"The value '" + value + "' for " + field + " is not a valid " + expectedType + ". " + schema`.

- [ ] **Step 1: Write the failing tests** — an AI service `interface Assistant { String decide(String request); }` built with `AiServices.builder(Assistant.class).chatModel(scripted).outputGuardrails(new TemplateOutputGuardrail<>(answers, schemas, "payments", Decision.class))`:
  - `matching_passesThroughProse`: scripted answer = polite approve sentence → `decide` returns that exact text; `answers.bind("payments", text, Decision.class)` is `Approve`; one model call.
  - `offForm_repromptsWithSchema_thenPasses`: answers `["Fine, go ahead.", "I reject the transfer because the limit is exceeded"]` → returns the second; the second request's last user message contains `"did not match any expected form"` and `"I reject the transfer because ${reason}"`.
  - `bindingFailure_repromptsNamingField`: first answer amount `5k` → second request contains `"'5k' for amount is not a valid BigDecimal"`.
  - `unmappedTemplate_reprompts_withMappedFormsOnly` (Review Focus 4): guardrail for `Approve.class` only; first answer is a reject sentence → reprompt contains the approve pattern and not `"I reject"`.
  - `neverMatches_failsAfterRetries` (Review Focus 3): always off-form → `decide` throws `dev.langchain4j.guardrail.OutputGuardrailException`; model calls = 1 + LC4j's default max retries (read the default from `OutputGuardrailsConfig` rather than hard-coding).
  - `badRecordType_failsOnFirstCall_notReprompt`: guardrail for `Wrong.class` (Task 2) → `IllegalStateException` surfaces, exactly one model call.

- [ ] **Step 2: Run** `mvn -q test -pl template-core -Dtest=TemplateOutputGuardrailTest` — Expected: compilation failure. (`langchain4j` — the AiServices artifact — is a test dependency of `template-core`; add it to the pom.)

- [ ] **Step 3: Implement** `TemplateOutputGuardrail`.

- [ ] **Step 4: Run** `mvn -q test -pl template-core` — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#37): output guardrail enforcing template forms`.

### Task 5: Adaptive tier and variation seeding

**Files:**
- Create: `template-core/src/main/java/io/casehub/langchain4j/template/AdaptiveOptions.java`
- Modify: `template-core/src/main/java/io/casehub/langchain4j/template/TemplateRegistries.java`
- Test: `template-core/src/test/java/io/casehub/langchain4j/template/AdaptiveRegistryTest.java`

**Interfaces:**
- Consumes: Task 1, `ScriptedChatModel` (Task 4).
- Produces:
  - `record AdaptiveOptions(ChatModel chatModel, double confidenceThreshold, Duration positiveTtl, Duration negativeTtl, int maxEntries)`; `static AdaptiveOptions defaults(ChatModel)` = `0.8`, `24h`, `1h`, `10000`; compact constructor: non-null model, threshold in (0,1], positive durations, `maxEntries > 0`.
  - `TemplateRegistries.adaptive(double scoreThreshold, AdaptiveOptions options)` → `new AdaptiveTemplateRegistry(tokenizerFactory, familyRegistry, strategies, scoreThreshold, new LlmAdaptiveFallback(model), confidenceThreshold, new ClassificationCache(positiveTtl, negativeTtl, maxEntries))` (same tokenizer/family/strategy construction as `nlp`, shared private helper).
  - `TemplateNamespace TemplateRegistries.seedVariations(UnifiedTemplateRegistry registry, VariationSeeder seeder, TemplateNamespace namespace)` — per template: `seeder.seed(def, language)`, drop variations reported by `CollisionDetector.detect(variations, def.variables(), ns, template, registry)` (WARN each), new `TemplateDefinition(name, patterns + safe variations, variables, messageFormat)`; `replaceOrRegister` the expanded namespace and return it (mirrors platform's `VariationSeedingService.expandWithVariations`, which uses `register`).

- [ ] **Step 1: Write the failing tests** — `AdaptiveRegistryTest`:
  - `novelPhrasing_classifiedByModel`: adaptive registry with the corpus; scripted model answers the classification prompt with the JSON `LlmAdaptiveFallback` expects for `approve-transfer` with fields `{amount: 5000, account: GB82}` (read its expected format from `LlmAdaptiveFallback`'s prompt/parse code); `extract("payments", "Go ahead and send 5000 over to GB82")` → `Matched approve-transfer`; the same text a second time → `Matched` with no further model call (cache).
  - `knownSentence_noModelCall`: exact approve sentence → `Matched`, zero model calls.
  - `nlpRegistry_neverCallsModel`: `nlp(0.5)` on the novel phrasing → not `Matched` (no model involved).
  - `seedVariations_addsPatterns_replacesLoaded`: corpus already registered; a fake `VariationSeeder` returning `["I okay the transfer of ${amount} to account ${account}"]` for `approve-transfer` → returned namespace's approve template has 2 patterns; `"I okay the transfer of 10 to account X"` now extracts `Matched`; no "already registered" exception.
  - `options_validate`: threshold `0` and `maxEntries 0` → `IllegalArgumentException`.

- [ ] **Step 2: Run** `mvn -q test -pl template-core -Dtest=AdaptiveRegistryTest` — Expected: compilation failure.

- [ ] **Step 3: Implement** `AdaptiveOptions`, `adaptive`, `seedVariations`.

- [ ] **Step 4: Run** `mvn -q test -pl template-core` — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#37): opt-in adaptive template registry and variation seeding`.

### Task 6: Quarkus wiring

**Files:**
- Create: `template/pom.xml` (deps `template-core`, `quarkus-arc`; test `quarkus-junit`; jandex plugin as in `crag/pom.xml`); `template/src/main/java/io/casehub/langchain4j/template/quarkus/TemplateBeans.java`, `AdaptiveTemplateBeans.java`, `CorpusStartupCheck.java`; tests in `template/src/test/java/io/casehub/langchain4j/template/quarkus/`; `template/src/test/resources/application.properties`, `corpus/payments.corpus.yaml`
- Modify: `pom.xml`, `bom/pom.xml`

**Interfaces:**
- Consumes: Tasks 1–5.
- Produces:
  - `TemplateBeans` (`@ApplicationScoped`): `@Produces @ApplicationScoped` `TemplateExtractor`, `TemplateAnswers`, `TemplateRenderer`, `TemplateSchemas` from the injected `UnifiedTemplateRegistry` (platform's `TemplateRegistryBeans` provides it).
  - `AdaptiveTemplateBeans` — `@IfBuildProperty(name = "casehub.langchain4j.template.adaptive.enabled", stringValue = "true")`; `@Produces @Alternative @Priority(…) @ApplicationScoped UnifiedTemplateRegistry adaptiveRegistry(ChatModel chatModel, config…)` (the `@Default` `ChatModel`; score threshold from `casehub.template.score-threshold`); a `StartupEvent` observer with `@Priority` later than platform's `CorpusRegistrar` that, when `adaptive.seed-variations=true`, re-reads `casehub.template.corpus-paths` with `TemplateRegistries.readCorpus` and calls `seedVariations` with `new LlmVariationSeeder(chatModel)` per namespace. The exact precedence mechanism is the builder's (spec); ledger it.
  - `CorpusStartupCheck` — `StartupEvent` observer: `casehub.template.corpus-paths` unset/blank → WARN once; set → `TemplateRegistries.readCorpus(paths)` (throws on a missing entry → startup fails).

- [ ] **Step 1: Write the failing tests** (profiles via `QuarkusTestProfile` config overrides; adaptive tests use a test `ChatModel` bean = `ScriptedChatModel`-like `@Singleton`):
  - `TemplateWiringTest`: corpus `classpath:corpus/payments.corpus.yaml` → injected `TemplateAnswers.bind("payments", <approve sentence>, Approve.class)` works; `TemplateRenderer` and `TemplateSchemas` injectable; a plain `AiServices` assistant built in the test with the injected beans and a `TemplateOutputGuardrail` reprompts once and passes.
  - `adaptiveOff_usesPlatformRegistry` (Review Focus 5): injected `UnifiedTemplateRegistry` is an `NlpTemplateRegistry` and not an `AdaptiveTemplateRegistry`; the test `ChatModel` is never called.
  - `AdaptiveOnTest` (build property `adaptive.enabled=true`): injected registry is `AdaptiveTemplateRegistry`; a novel phrasing is classified through the test `ChatModel`.
  - `SeedVariationsTest` (`adaptive.enabled=true`, `seed-variations=true`, the test model answering the seeding prompt with one variation): after startup the variation extracts `Matched`.
  - `MissingCorpusTest`: unit-test `CorpusStartupCheck`'s check method with a missing `classpath:` entry → `IllegalStateException` naming it (a failing-startup `@QuarkusTest` is not needed).

- [ ] **Step 2: Run** `mvn -q test -pl template -am` — Expected: FAIL.

- [ ] **Step 3: Implement** the pom and the three classes.

- [ ] **Step 4: Run** — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#37): Quarkus wiring for templates`.

### Task 7: Spring Boot wiring

**Files:**
- Create: `template-spring/pom.xml` (deps `template-core`, `spring-boot-autoconfigure`; test `spring-boot-test`, `langchain4j`); `template-spring/src/main/java/io/casehub/langchain4j/template/spring/TemplateAutoConfiguration.java`, `TemplateProperties.java`; `.../META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`; test `TemplateAutoConfigurationTest.java`
- Modify: `pom.xml`, `bom/pom.xml`

**Interfaces:**
- Consumes: Tasks 1–5.
- Produces: `TemplateAutoConfiguration` (`@AutoConfiguration`, `@EnableConfigurationProperties(TemplateProperties.class)`):
  - `@Bean @ConditionalOnMissingBean UnifiedTemplateRegistry casehubTemplateRegistry(TemplateProperties, ObjectProvider<ChatModel>, BeanFactory)` — NLP, or adaptive when `adaptive.enabled` (model = bean named `adaptive.chat-model`, else the unique `ChatModel`; none/ambiguous → `IllegalStateException` naming `casehub.langchain4j.template.adaptive.chat-model`); then `register(readCorpus(corpusPaths))` (missing entry → context fails; none configured → WARN); then, when `adaptive.seed-variations`, `seedVariations` per namespace with `new LlmVariationSeeder(model)`.
  - `@Bean @ConditionalOnMissingBean` `TemplateExtractor`, `TemplateAnswers`, `TemplateRenderer`, `TemplateSchemas`.
  - `TemplateProperties` (`@ConfigurationProperties("casehub.langchain4j.template")`) with the Global Constraints defaults.

- [ ] **Step 1: Write the failing tests** — `TemplateAutoConfigurationTest` (`ApplicationContextRunner`):
  - `corpus_registersBeans_bindWorks`.
  - `noCorpus_startsWithBeans`.
  - `missingCorpus_failsContext` — root cause message names the path.
  - `adaptive_usesNamedModel`: two `ChatModel` beans, `adaptive.chat-model=classifier` → the registry is `AdaptiveTemplateRegistry` and a novel phrasing calls only `classifier`.
  - `adaptive_ambiguousModel_fails` — message names `casehub.langchain4j.template.adaptive.chat-model`.
  - `adaptiveOff_neverTouchesChatModel`: a `ChatModel` bean that throws if called; extraction of the novel phrasing → not `Matched`, no exception.
  - `userRegistry_backsOff`: an application `UnifiedTemplateRegistry` bean is used by `TemplateAnswers`.

- [ ] **Step 2: Run** `mvn -q test -pl template-spring -am` — Expected: FAIL.

- [ ] **Step 3: Implement** the auto-configuration and properties.

- [ ] **Step 4: Run** — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#37): Spring Boot wiring for templates`.

### Task 8: Docs, example, roadmap

**Files:**
- Create: `template-core/README.md` ("## Why this module exists": D8 different category — prose ⇄ structure without JSON mode); `examples/src/main/java/io/casehub/langchain4j/examples/TemplateExample.java`; `examples/src/main/resources/corpus/payments.corpus.yaml`; `examples/src/test/java/io/casehub/langchain4j/examples/TemplateExampleTest.java`
- Modify: `docs/guides/consumer-guide.md` (section per the spec's "Deliverables": templates vs JSON mode, corpus format, `@Template` records and sealed interfaces, guarded `String` method + `answers.bind`, why not a record return type, schema text in `@SystemMessage`, rendering, adaptive tier and its cost, Quarkus/Spring/plain wiring incl. quarkus-langchain4j guardrail beans (untested), properties table, known limits); `examples/pom.xml` (deps `template-core`, `simulation-core`); `ARC42STORIES.MD` (C31 ✅, container line 179 → "TemplateRenderer + extraction OutputGuardrail — platform template registry", J4 status, §9.3 row); `CLAUDE.md` is **not** touched.

- [ ] **Step 1: Write the failing test** — `TemplateExampleTest.reprompts_thenBinds`: `TemplateExample.run(tempDir)` builds a `SimulatedChatModel` over a replay corpus it writes (two conversation-keyed exchanges: first answer off-form, second — after the guardrail's reprompt — the reject sentence), and returns the bound `Decision`; assert it is `Reject("the limit is exceeded")` and that the replayed model answered twice.

- [ ] **Step 2: Run** `mvn -q test -pl examples -am -Dtest=TemplateExampleTest` — Expected: FAIL.

- [ ] **Step 3: Implement** the example; write the docs.

- [ ] **Step 4: Run** `mvn clean install` — Expected: BUILD SUCCESS (BomCoverageTest included).

- [ ] **Step 5: Commit** `docs(#37): templates guide, example and roadmap` with `Closes #37`.
