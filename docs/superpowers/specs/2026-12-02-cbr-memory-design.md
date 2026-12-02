# CBR Memory — Design

**Issue:** #39 (epic #35) · **Chapter:** C19 · **Date:** 2026-12-02

## Intent

LangChain4j agents remember what was *said* (chat memory) but not what *worked*. Case-based reasoning
gives them experience: retrieve past cases similar to the current problem, show the model how they
were solved and how that turned out, and learn from the outcome of each new case. neocortex already
implements CBR (`casehub-neocortex-memory-api`, `CbrRecordStore`, with in-memory, JPA, Spring JPA and
Qdrant stores); CaseHub's engine uses it for case routing. This module brings it to LangChain4j
applications in the shape LangChain4j developers already use for context: retrieval.

Roadmap fit (#32, #35): community module; D8 — different category (experience-based learning, not
conversation persistence).

## Goals

- A `ContentRetriever` that turns a query into a CBR query and returns similar past cases as
  `Content` the model reads ("similar problem → solution → outcome"), composing with LangChain4j RAG
  (augmentors, query routers) and with this repo's tenancy, CRAG and tracking.
- An explicit API to **retain** a new case (problem, solution, outcome, features) and to **record
  the outcome** of a retrieved case later — the learning loop #39 describes.
- Quarkus and Spring Boot wiring; plain Java usable without either.

## Non-goals

- Automatic case creation from conversations (approach C was rejected: no reliable notion of
  "solution" and "outcome" in a chat turn).
- Agent `@Tool`s for CBR (approach B) — a later addition over the same API.
- LLM-based feature extraction — a later `CaseFeatureExtractor` implementation (needs #37-style
  structured extraction).
- Plan adaptation, ensembles, supersession admin and retention jobs — neocortex features left to
  direct use of `CbrRecordStore`.
- Semantic text similarity in feature-only stores: their `Text` features match exactly; adding
  pluggable similarity to neocortex's in-memory/JPA stores is an upstream follow-up for neocortex.

## Anti-goals

- **No hidden heuristics on the question text.** CaseHub's engine derives CBR features only from
  what the developer declares (JQ or a lambda over structured context); this module does the same.
  No automatic tokenisation of the question into features.
- **Never silently join the application's RAG.** Past cases in every prompt change model behaviour;
  the developer adds the retriever where they want it.

## Constraints

- LangChain4j 1.19.0, Quarkus 3.39.3, Spring Boot 4.1.1; three-module pattern `cbr-memory-core`,
  `cbr-memory`, `cbr-memory-spring`; artifact IDs `casehub-langchain4j-cbr-memory-core|cbr-memory|cbr-memory-spring`;
  package root `io.casehub.langchain4j.cbr`; BOM entries.
- Depends on `casehub-neocortex-memory-api` (SPI) only; the store implementation comes from the
  application (neocortex `memory-cbr-inmem`, `memory-cbr-jpa`, `memory-cbr-spring-jpa`,
  `memory-qdrant`, or its own `CbrRecordStore` bean).
- Mirror CaseHub engine's CBR conventions (`CbrConfig`): explicit feature extraction, `problem` text
  carried separately with a `vectorWeight`, `topK`, `minSimilarity`, `weights`, `domain`, `caseType`.

## Approaches

**How the developer uses CBR** (decided in conversation):

| | Approach | Trade-off |
|---|---|---|
| **A (chosen)** | `ContentRetriever` returning similar cases + explicit retain / record-outcome API | Fits LangChain4j RAG and this repo's decorators; the developer decides when a case is retained |
| B | Agent `@Tool`s (`findSimilarCases`, `recordCase`) | Flexible, but relies on the model's discipline and is harder to test |
| C | Automatic case per exchange | Magic, but no clear solution/outcome; noisy corpus |

**Where query features come from** (decided after checking neocortex and engine):

| | Approach | Trade-off |
|---|---|---|
| **1 (chosen, engine-aligned)** | Developer-supplied `CaseFeatureExtractor` (query → features); question text always sent as `problem` | Deterministic, matches engine; no features → no retrieval |
| 2 | LLM extracts features per schema | Extra model call per retrieval, non-deterministic |
| 3 | Question text only, Qdrant only | Simplest; excludes in-memory and JPA stores |

Finding that shaped option 1: neocortex's in-memory, JPA and Spring JPA stores retrieve by typed
features only (a `Text` feature matches exactly); only the Qdrant store embeds the `problem` text.

## What was decided

### Core API (`cbr-memory-core`)

- **`CaseFeatureExtractor`** — `Map<String, FeatureValue> extract(Query query)`. Functional interface.
  The query carries the text and LangChain4j `Metadata` (chat message, chat memory, invocation
  context with `InvocationParameters`), so extractors can read structured values an AI service passes
  (e.g. customer id, amount) as well as the text. An empty map means "nothing to compare" → no
  retrieval.
- **`CaseMemoryConfig`** (record): `domain` (default `"solution"`, neocortex's `CbrCaseEntry.DOMAIN`),
  `caseType` (required), `topK` (default 3), `minSimilarity` (default 0.0), `weights` (default
  empty), `retrievalMode` (default `FEATURE_ONLY`), `vectorWeight` (default 0.5 — used only in
  `HYBRID`). *(builder-check call: `CbrQuery.of` defaults to `HYBRID`, and the in-memory and JPA
  stores log a warning on every hybrid retrieval with a `problem` — so the default is
  `FEATURE_ONLY`, which sends no `problem`; Qdrant users set `HYBRID`.)*
- **`CaseMemory`** — the facade over a `CbrRecordStore`:
  - `CaseMemory(CbrRecordStore store, CaseMemoryConfig config, CbrRecordSchema schema,
    Supplier<String> tenantId, Clock clock)`; the schema (`null` → `CbrRecordSchema(caseType,
    List.of())`) is always registered at construction. *(builder-check call: Qdrant's
    `recordOutcome` only updates cases of registered schemas, so a schema — empty if the developer
    declares none — is always registered.)*
  - `List<PastCase> similar(String problem, Map<String, FeatureValue> features)` — builds
    `CbrQuery.of(tenant, new MemoryDomain(domain), Path.root(), caseType, features, topK)
    .withMinSimilarity(..).withWeights(..).withRetrievalMode(..).withScopeDecay(new ScopeDecay.Step(1.0))`,
    adding `.withProblem(problem).withVectorWeight(..)` only in `HYBRID`, and calls
    `retrieveSimilar(query, CbrFeatureRecord.class)` — mirroring engine's `CbrRetrievalService`.
  - `String retain(String problem, String solution, String outcome, double confidence,
    Map<String, FeatureValue> features)` and an overload with `String entityId` — stores a
    `CbrFeatureRecord` (`Confidence(ConfidenceOrigin.STATED, confidence, null)`) with
    `store(record, caseType, entityId, domain, tenant, caseId, Path.root())`. **`CaseMemory` mints the
    case id** (a UUID) and returns it — stores match outcomes and matches on the caller's `caseId`,
    not on `store()`'s return value. `entityId` defaults to `"langchain4j"`; passing the user's id
    lets `CbrRecordStore.eraseEntity` erase a person's cases (GDPR). *(builder-check call; engine
    passes its own case id the same way.)*
  - `void recordOutcome(String caseId, double successRate, String detail)` —
    `CbrOutcome.of(successRate, detail, observedAt)` → `store.recordOutcome(caseId, outcome, tenant)`;
    neocortex moves the case's confidence toward the success rate **and replaces the stored outcome
    text with `SUCCESS` / `PARTIAL` / `FAILURE`** (its semantics; documented). Stores ignore an outcome
    not newer than the last one, so `observedAt` is the clock's instant, bumped by 1 ns when it would
    not be later than the previous outcome this `CaseMemory` recorded for that case.
    *(builder-check calls)*
  - `PastCase` (record): `caseId`, `problem`, `solution`, `outcome`, `confidence`, `score`.
- **`CaseMemoryContentRetriever implements ContentRetriever`** —
  `(CaseMemory memory, CaseFeatureExtractor extractor, CaseFormatter formatter)`:
  - features = `extractor.extract(query)`; empty → empty list (DEBUG log).
  - one `Content` per `PastCase`; text from `CaseFormatter` (default below); segment metadata:
    `cbr_case_id`, `cbr_score`, `casehub_tenant_id` = the tenant (so the tenancy decorator keeps the
    content); content metadata `SCORE` = similarity. **No `source_document_id`**: case retrievals are
    not document retrievals. CBR retrieval tracking is neocortex's (`memory-cbr-tracking` decorates
    the store); learning goes through `recordOutcome`. *(builder-check call: tracking records
    `source_document_id` under a document corpus and nothing routes that feedback to a case.)*
  - store or extraction failure → WARN and an empty list: a CBR failure never fails the question.
- **`CaseFormatter`** — `String format(PastCase)`; default:

  ```
  Similar past case (similarity 0.87):
  Problem: <problem>
  Solution: <solution>
  Outcome: <outcome>
  ```

  (`Outcome` line omitted when null.)

### Tenancy

Tenant from `CurrentPrincipal.tenancyId()` when such a bean exists, else `"default"` (same rule as
tracking). A principal without a tenancy ID → no retrieval and no retain (WARN once) — never under
another tenant.

### Framework wiring

Classpath activation provides beans; it never inserts the retriever into the application's RAG.

- **"A store exists"** means a `CbrRecordStore` bean other than neocortex's `NoOpCbrRecordStore`
  (an `@DefaultBean` the `memory` module always provides). *(builder-check call: otherwise every app
  with neocortex memory on the classpath would need `case-type`.)*
- **Quarkus (`cbr-memory`)**: when a store exists, produce `CaseMemory` (config from
  `casehub.langchain4j.cbr.*`) and a `CaseMemoryContentRetriever` bean qualified
  `@Identifier("caseMemory")` (qualified so it never becomes the default `ContentRetriever` and
  never collides with the application's). The retriever needs a `CaseFeatureExtractor` bean; without
  one, `CaseMemory` is still produced (retain/record outcome work) and the retriever bean is not
  (INFO). No `CbrRecordStore` → nothing produced (INFO).
- **Spring Boot (`cbr-memory-spring`)**: same beans, `@ConditionalOnBean(CbrRecordStore)`; retriever
  bean named `caseMemoryRetriever`, `@ConditionalOnBean(CaseFeatureExtractor)`.
- Composition: the retriever is tenant-scoped already (the CBR query carries the tenant). In Spring,
  tenancy and CRAG wrap every `ContentRetriever` bean — `casehub_tenant_id` keeps tenancy from
  dropping cases, and CRAG grading cases against the question is useful; **tracking-spring skips
  `caseMemoryRetriever` by name**, as it already skips the hybrid-search bean (a one-line change in
  `TrackingAutoConfiguration`). In Quarkus those decorators wrap only `@Default` retrievers, so the
  qualified case-memory retriever is not wrapped — consistent with "tenant-scoped already" and
  documented. The guide shows wiring with `DefaultQueryRouter` alongside a document retriever.
  *(builder-check calls)*

### Configuration

| Property | Default |
|---|---|
| `casehub.langchain4j.cbr.case-type` | — (required when a store exists) |
| `casehub.langchain4j.cbr.domain` | `solution` |
| `casehub.langchain4j.cbr.top-k` | `3` |
| `casehub.langchain4j.cbr.min-similarity` | `0.0` |
| `casehub.langchain4j.cbr.retrieval-mode` | `FEATURE_ONLY` (`HYBRID` for stores that embed `problem`) |
| `casehub.langchain4j.cbr.vector-weight` | `0.5` (only in `HYBRID`) |

Missing `case-type` with a store present → startup failure naming the property. A
`CbrRecordSchema` bean, when present, is the schema; otherwise an empty one is registered.

### Deliverables beyond code

- Consumer guide section (what CBR is, store choice — semantic only with Qdrant, feature extractor,
  retain/outcome loop, wiring with a query router, metadata contract).
- Offline example in `examples` with its test (in-memory store: retain two cases, retrieve the
  closer one, record an outcome, see confidence change).
- `cbr-memory-core/README.md` with "Why this module exists" (D8); ARC42 C19 entry; BOM entries.
- An upstream note for neocortex (pluggable text similarity in feature-only stores) — issue text in
  the PR, filed only with the owner's go-ahead.

## Left to the builder

- Class internals, logging wording, package layout below `io.casehub.langchain4j.cbr`.
- How Quarkus makes the beans conditional (lookup of `Instance<CbrRecordStore>` at production time vs
  build-time conditions), as long as an application without a store starts unchanged.
- Test structure following the existing modules (core unit tests with neocortex's in-memory store,
  `@QuarkusTest`, `ApplicationContextRunner`).

## Known limits (to document)

- Semantic similarity of the question text only with a store that embeds `problem` (Qdrant); other
  stores compare declared features, and a `Text` feature matches exactly.
- Without a `CaseFeatureExtractor` there is no retrieval (by design, as in engine).
- After the first `recordOutcome`, a case's outcome text reads `SUCCESS` / `PARTIAL` / `FAILURE`
  (neocortex replaces it).
- One case type and domain per application configuration; several need several `CaseMemory`
  instances built by hand.
