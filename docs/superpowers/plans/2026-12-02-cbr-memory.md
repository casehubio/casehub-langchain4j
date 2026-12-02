# CBR Memory Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Case-based reasoning for LangChain4j: a `ContentRetriever` returning similar past cases from a neocortex `CbrRecordStore`, plus an explicit retain / record-outcome API, wired for Quarkus and Spring Boot.

**Architecture:** `cbr-memory-core` holds `CaseMemory` (the facade over `CbrRecordStore`, mirroring engine's `CbrRetrievalService` query building), `CaseMemoryContentRetriever` and its two extension points (`CaseFeatureExtractor`, `CaseFormatter`). `cbr-memory` (Quarkus) and `cbr-memory-spring` only declare beans when a real store exists; the developer adds the retriever to their RAG.

**Tech Stack:** Java 21, LangChain4j 1.19.0, Quarkus 3.39.3, Spring Boot 4.1.1, `casehub-neocortex-memory-api` 0.4-SNAPSHOT (tests: `casehub-neocortex-memory-cbr-inmem`).

**Spec:** `docs/superpowers/specs/2026-12-02-cbr-memory-design.md`

## Global Constraints

- Modules `cbr-memory-core`, `cbr-memory`, `cbr-memory-spring`; artifact IDs `casehub-langchain4j-cbr-memory-core|cbr-memory|cbr-memory-spring`; package root `io.casehub.langchain4j.cbr`; all three in the BOM and root `dependencyManagement`.
- Depends on `casehub-neocortex-memory-api` only; stores come from the application.
- Properties: `casehub.langchain4j.cbr.case-type` (required when a store exists), `.domain` (`solution`), `.top-k` (`3`), `.min-similarity` (`0.0`), `.retrieval-mode` (`FEATURE_ONLY`), `.vector-weight` (`0.5`, only in `HYBRID`).
- "A store exists" = a `CbrRecordStore` bean that is not a default bean (neocortex's `NoOpCbrRecordStore` is `@DefaultBean`).
- Retriever bean: Quarkus `@Identifier("caseMemory")`; Spring bean name `caseMemoryRetriever`. Never the default `ContentRetriever`.
- Content metadata: segment `cbr_case_id`, `cbr_score`, `casehub_tenant_id`; content `ContentMetadata.SCORE`; **no** `source_document_id`.
- Tenant: `CurrentPrincipal.tenancyId()` when such a bean exists, else `"default"`; blank tenant → no retrieval / no retain (WARN once).
- A CBR failure never fails the question: retriever logs WARN and returns an empty list.
- Commits: `Refs #39` (last commit `Closes #39`), end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`; stage by explicit path, never local tool files.

## Review Focus

1. Two outcomes recorded for one case within the same clock instant → both applied (Task 1 `recordOutcome_twiceSameInstant_bothApplied`).
2. A principal without a tenancy ID → `similar` returns empty and `retain` refuses without storing, never under another tenant (Task 1 `blankTenant_neitherRetrievesNorRetains`).
3. The store throws during retrieval → retriever returns empty, question still answered (Task 2 `storeFailure_returnsEmpty`).
4. Quarkus app whose only `CbrRecordStore` is a default bean and no `case-type` set → starts; using `CaseMemory` fails clearly (Task 3 `defaultBeanStoreOnly_startsWithoutCaseMemory`).
5. Spring app with tracking and tenancy on the classpath → the case retriever is tenant-wrapped but not tracking-wrapped, and tenancy keeps its contents (Task 4 `withTrackingAndTenancy_caseRetrieverKeepsContents_notTracked`).

---

### Task 1: CaseMemory over CbrRecordStore

**Files:**
- Create: `cbr-memory-core/pom.xml`; `cbr-memory-core/src/main/java/io/casehub/langchain4j/cbr/CaseMemoryConfig.java`, `PastCase.java`, `CaseMemory.java`
- Modify: `pom.xml` (module; dependencyManagement for `casehub-neocortex-memory-api`, `casehub-neocortex-memory-cbr-inmem` at `${version.io.casehub}`, and the three own artifacts), `bom/pom.xml`
- Test: `cbr-memory-core/src/test/java/io/casehub/langchain4j/cbr/CaseMemoryTest.java`

**Interfaces:**
- Produces:
  - `record CaseMemoryConfig(String domain, String caseType, int topK, double minSimilarity, Map<String, Double> weights, RetrievalMode retrievalMode, double vectorWeight)`; `static CaseMemoryConfig of(String caseType)` with the defaults; compact constructor rejects blank `caseType`, `topK < 1`.
  - `record PastCase(String caseId, String problem, String solution, String outcome, double confidence, double score)`.
  - `class CaseMemory`: `CaseMemory(CbrRecordStore store, CaseMemoryConfig config, CbrRecordSchema schema, Supplier<String> tenantId, Clock clock)` (registers `schema`, or `new CbrRecordSchema(caseType, List.of())` when null); `List<PastCase> similar(String problem, Map<String, FeatureValue> features)`; `String retain(String problem, String solution, String outcome, double confidence, Map<String, FeatureValue> features)`; `String retain(..., String entityId)` (default entity `"langchain4j"`); `void recordOutcome(String caseId, double successRate, String detail)`; `CaseMemoryConfig config()`; `Optional<String> tenant()` (empty when blank, WARN once).
  - Query exactly as the spec: `CbrQuery.of(tenant, new MemoryDomain(domain), Path.root(), caseType, features, topK).withMinSimilarity(..).withWeights(..).withRetrievalMode(..).withScopeDecay(new ScopeDecay.Step(1.0))`, plus `.withProblem(problem).withVectorWeight(..)` only when `retrievalMode == HYBRID`; `retrieveSimilar(query, CbrFeatureRecord.class)`.
  - Retain: case id = `UUID.randomUUID().toString()`; `CbrFeatureRecord(problem, solution, outcome, new Confidence(ConfidenceOrigin.STATED, confidence, null), features, null, null)`; `store.store(record, caseType, entityId, domain, tenant, caseId, Path.root())`; returns the minted id.
  - Outcome: `observedAt` = `clock.instant()`, bumped to `last + 1ns` when not after the last instant recorded for that case by this instance.

- [ ] **Step 1: Write the failing tests** — `CaseMemoryTest` with neocortex `InMemoryCbrRecordStore`, schema `CbrRecordSchema.of("support", new FeatureField.Categorical("category"), new FeatureField.Numeric("amount"))`, tenant `"acme"`, a fixed `Clock`:
  - `retainThenSimilar_returnsCase`: retain `("card declined", "retry with 3DS", "resolved", 0.8, {category: payments, amount: 120})`; `similar(null, {category: payments, amount: 110})` → one `PastCase` with the returned id, `solution "retry with 3DS"`, `score > 0`.
  - `similar_respectsTopKAndCaseType`: 5 cases retained, `topK 3` → 3 results; a case stored by another `CaseMemory` with case type `"other"` is never returned.
  - `recordOutcome_movesConfidence`: confidence after `recordOutcome(id, 1.0, "worked")` > 0.8, and the outcome text becomes `"SUCCESS"`.
  - `recordOutcome_twiceSameInstant_bothApplied` (Review Focus 1): `recordOutcome(id, 0.0, …)` twice with the fixed clock → confidence strictly lower than after one.
  - `blankTenant_neitherRetrievesNorRetains` (Review Focus 2): tenant supplier returns `""` → `similar` empty, `retain` throws `IllegalStateException`, store size unchanged.
  - `otherTenant_notReturned`: case retained under `"acme"` is not found by a `CaseMemory` for `"globex"`.
  - `hybrid_sendsProblem_featureOnly_doesNot`: with a recording `CbrRecordStore` wrapper (`DelegatingCbrRecordStore`), the captured `CbrQuery.problem()` is null in `FEATURE_ONLY` and equals the text in `HYBRID` with `vectorWeight 0.5`.
  - `config_rejectsBlankCaseType`.

- [ ] **Step 2: Run** `mvn -q test -pl cbr-memory-core -am` — Expected: compilation failure.

- [ ] **Step 3: Implement** the pom (deps `casehub-neocortex-memory-api`, `langchain4j-core`, `jboss-logging`; test `casehub-neocortex-memory-cbr-inmem`), `CaseMemoryConfig`, `PastCase`, `CaseMemory`.

- [ ] **Step 4: Run** — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#39): CaseMemory over a neocortex CbrRecordStore`.

### Task 2: The retriever

**Files:**
- Create: `cbr-memory-core/src/main/java/io/casehub/langchain4j/cbr/CaseFeatureExtractor.java`, `CaseFormatter.java`, `CaseMemoryContentRetriever.java`
- Test: `cbr-memory-core/src/test/java/io/casehub/langchain4j/cbr/CaseMemoryContentRetrieverTest.java`

**Interfaces:**
- Consumes: `CaseMemory.similar`, `CaseMemory.tenant`, `PastCase`.
- Produces:
  - `@FunctionalInterface interface CaseFeatureExtractor { Map<String, FeatureValue> extract(Query query); }`
  - `@FunctionalInterface interface CaseFormatter { String format(PastCase pastCase); static CaseFormatter defaultFormatter(); }` — default text exactly:
    `Similar past case (similarity %.2f):\nProblem: %s\nSolution: %s\nOutcome: %s` (Locale.ROOT; the `Outcome` line omitted when outcome is null).
  - `class CaseMemoryContentRetriever implements ContentRetriever` — `(CaseMemory memory, CaseFeatureExtractor extractor, CaseFormatter formatter)` and `(CaseMemory, CaseFeatureExtractor)` (default formatter). Metadata keys as constants `CASE_ID_KEY = "cbr_case_id"`, `SCORE_KEY = "cbr_score"`, `TENANT_KEY = "casehub_tenant_id"`.

- [ ] **Step 1: Write the failing tests** — `CaseMemoryContentRetrieverTest` (in-memory store as in Task 1; extractor reading `category` from the query text, e.g. `"payments: card declined"` → `{category: payments}`):
  - `retrieve_returnsFormattedCases`: text equals the default format for the retained case with similarity to two decimals.
  - `retrieve_setsMetadata_noSourceDocumentId`: segment metadata has `cbr_case_id` = retained id, `cbr_score`, `casehub_tenant_id = "acme"`, and no `source_document_id`; content metadata `SCORE` equals the score.
  - `emptyFeatures_noRetrieval`: extractor returns `Map.of()` → empty list and the store's `retrieveSimilar` is never called (recording wrapper).
  - `storeFailure_returnsEmpty` (Review Focus 3): wrapper throwing `RuntimeException` from `retrieveSimilar` → empty list.
  - `extractorFailure_returnsEmpty`.
  - `customFormatter_used`.
  - `extractorSeesInvocationParameters`: a query whose metadata carries `InvocationParameters` with `customerTier=gold` → the extractor receives it (assert via captured query).

- [ ] **Step 2: Run** `mvn -q test -pl cbr-memory-core -Dtest=CaseMemoryContentRetrieverTest` — Expected: FAIL (classes missing).

- [ ] **Step 3: Implement** the three types.

- [ ] **Step 4: Run** `mvn -q test -pl cbr-memory-core` — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#39): case memory ContentRetriever`.

### Task 3: Quarkus wiring

**Files:**
- Create: `cbr-memory/pom.xml` (deps `cbr-memory-core`, `casehub-platform-api`, `quarkus-arc`; test `quarkus-junit`, `casehub-neocortex-memory-cbr-inmem`; jandex plugin as in `crag/pom.xml`); `cbr-memory/src/main/java/io/casehub/langchain4j/cbr/quarkus/CaseMemoryBeans.java`; tests in `cbr-memory/src/test/java/io/casehub/langchain4j/cbr/quarkus/`
- Modify: `pom.xml`, `bom/pom.xml`

**Interfaces:**
- Consumes: Tasks 1–2.
- Produces: `CaseMemoryBeans` (`@ApplicationScoped`):
  - `static boolean isRealStore(Bean<?> bean)` — false for `InjectableBean#isDefaultBean()`.
  - **Plan-level ruling (spec says "nothing produced" without a store):** a CDI producer cannot be withdrawn at runtime without a deployment module, so the beans are always declared and stay inert: the app starts unchanged, and *using* them without a real store throws `IllegalStateException` naming the missing `CbrRecordStore` (or `CaseFeatureExtractor` for the retriever). Eager validation of `case-type` runs at `StartupEvent` **only when a real store exists**. The executor ledgers this ruling.
  - `@Produces @ApplicationScoped CaseMemory caseMemory(...)` resolving the store via `BeanManager` (non-default beans only, ArC resolution rules), config from properties (missing `case-type` → `IllegalStateException` naming `casehub.langchain4j.cbr.case-type`), optional `Instance<CbrRecordSchema>`, tenant from `Instance<CurrentPrincipal>` (else `"default"`), `Clock.systemUTC()`.
  - `@Produces @ApplicationScoped @Identifier("caseMemory") ContentRetriever caseMemoryRetriever(CaseMemory, Instance<CaseFeatureExtractor>)` — throws on use without an extractor (INFO at startup when a store exists but no extractor).

- [ ] **Step 1: Write the failing tests** (test profiles toggle beans with `@IfBuildProperty(name = "casehub.test.cbr", stringValue = …)`):
  - `CaseMemoryWiringTest` (profile: in-memory store via `memory-cbr-inmem` alternative, a test `CaseFeatureExtractor`, `case-type=support`): `CaseMemory` retains and the `@Identifier("caseMemory")` retriever returns the case; the injected default `ContentRetriever` (a test app retriever) is the app's.
  - `NoExtractorTest`: store present, no extractor → `CaseMemory` works; the retriever throws `IllegalStateException` naming `CaseFeatureExtractor` on `retrieve`.
  - `defaultBeanStoreOnly_startsWithoutCaseMemory` (Review Focus 4): only a test `@DefaultBean CbrRecordStore`, no `case-type`, and `memory-cbr-inmem` excluded via `quarkus.arc.exclude-types` → app starts; calling `CaseMemory.similar` throws `IllegalStateException` naming `CbrRecordStore`.
  - `MissingCaseTypeTest`: unit test of the config-reading helper → message names the property.

- [ ] **Step 2: Run** `mvn -q test -pl cbr-memory -am` — Expected: FAIL.

- [ ] **Step 3: Implement** `CaseMemoryBeans` and the pom.

- [ ] **Step 4: Run** — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#39): Quarkus wiring for case memory`.

### Task 4: Spring Boot wiring and tracking exclusion

**Files:**
- Create: `cbr-memory-spring/pom.xml` (deps `cbr-memory-core`, `casehub-platform-api`, `spring-boot-autoconfigure`; test `spring-boot-test`, `casehub-neocortex-memory-cbr-inmem`, `casehub-langchain4j-tracking-spring`, `casehub-langchain4j-tenancy-spring`, `casehub-langchain4j-tracking-core` test-jar); `cbr-memory-spring/src/main/java/io/casehub/langchain4j/cbr/spring/CaseMemoryAutoConfiguration.java`; `.../META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`; test `CaseMemoryAutoConfigurationTest.java`
- Modify: `tracking-spring/src/main/java/io/casehub/langchain4j/tracking/spring/TrackingAutoConfiguration.java` (skip bean name `caseMemoryRetriever` alongside `casehubHybridRetriever`), `tracking-spring` test for it; `pom.xml`; `bom/pom.xml`

**Interfaces:**
- Consumes: Tasks 1–2.
- Produces: `CaseMemoryAutoConfiguration` (`@AutoConfiguration`): `CaseMemory` bean when a non-default `CbrRecordStore` bean exists (`@ConditionalOnBean`; missing `case-type` → context fails naming it); `caseMemoryRetriever` (`ContentRetriever`, `@ConditionalOnBean(CaseFeatureExtractor.class)`); `static final String RETRIEVER_BEAN_NAME = "caseMemoryRetriever"`. Tracking uses its own literal `"caseMemoryRetriever"` (tracking-spring must not depend on cbr-memory).

- [ ] **Step 1: Write the failing tests** — `CaseMemoryAutoConfigurationTest` (`ApplicationContextRunner`, `InMemoryCbrRecordStore` bean):
  - `store_registersCaseMemory_andRetrieverWithExtractor`.
  - `noExtractor_noRetriever`; `noStore_nothing`.
  - `missingCaseType_failsContext` — root cause names `casehub.langchain4j.cbr.case-type`.
  - `withTrackingAndTenancy_caseRetrieverKeepsContents_notTracked` (Review Focus 5): with `TrackingAutoConfiguration`, `TenancyAutoConfiguration`, a `RecordingTracker` and a `CurrentPrincipal` for tenant `acme` → `caseMemoryRetriever` returns the retained case, the tracker recorded nothing.
  - In `tracking-spring`: `caseMemoryRetriever_notWrapped` (bean of that name stays unwrapped).

- [ ] **Step 2: Run** `mvn -q test -pl cbr-memory-spring,tracking-spring -am` — Expected: FAIL.

- [ ] **Step 3: Implement** the auto-configuration and the tracking exclusion.

- [ ] **Step 4: Run** — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#39): Spring Boot wiring for case memory; tracking skips the case retriever`.

### Task 5: Docs, example, roadmap

**Files:**
- Create: `cbr-memory-core/README.md` ("## Why this module exists": D8 different category); `examples/src/main/java/io/casehub/langchain4j/examples/CaseMemoryExample.java`; `examples/src/test/java/io/casehub/langchain4j/examples/CaseMemoryExampleTest.java`
- Modify: `docs/guides/consumer-guide.md` (section: what CBR gives, store choice and that semantic text similarity needs Qdrant + `HYBRID`, `CaseFeatureExtractor` with an `InvocationParameters` example, retain → recordOutcome loop and that outcome text becomes `SUCCESS/PARTIAL/FAILURE`, wiring with `DefaultQueryRouter`, metadata contract, Quarkus not decorator-wrapped, properties table rows, known limits); `examples/pom.xml` (deps `cbr-memory-core`, `casehub-neocortex-memory-cbr-inmem`); `ARC42STORIES.MD` (C19 ✅, §9.3 row, J4 status).

- [ ] **Step 1: Write the failing test** — `CaseMemoryExampleTest.retainRetrieveLearn`: `CaseMemoryExample.run()` returns a result whose retrieved case is the closer of two retained ones and whose confidence after a successful outcome is higher than before.

- [ ] **Step 2: Run** `mvn -q test -pl examples -am -Dtest=CaseMemoryExampleTest` — Expected: FAIL.

- [ ] **Step 3: Implement** the example; write the docs.

- [ ] **Step 4: Run** `mvn clean install` — Expected: BUILD SUCCESS (BomCoverageTest included).

- [ ] **Step 5: Commit** `docs(#39): case memory guide, example and roadmap` with `Closes #39`.
