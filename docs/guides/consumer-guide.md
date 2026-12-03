# Consumer Guide — casehub-langchain4j

Enterprise enrichment for LangChain4j applications. Add CaseHub's audit, tenancy, trust and
hybrid retrieval to an existing LC4j app without replacing its providers or stores.

This guide describes what each module does today. Where something needs a line of code or does
not work yet, it says so.

---

## Getting Started

Import the BOM and pick modules. Each group has a Quarkus artifact (bare name) and a Spring Boot
artifact (`-spring`); the `-core` artifacts are pure Java and come in transitively.

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>io.casehub.langchain4j</groupId>
            <artifactId>casehub-langchain4j-bom</artifactId>
            <version>${casehub.version}</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
    <!-- Quarkus -->
    <dependency>
        <groupId>io.casehub.langchain4j</groupId>
        <artifactId>casehub-langchain4j-audit</artifactId>
    </dependency>
    <!-- Spring Boot: casehub-langchain4j-audit-spring -->
</dependencies>
```

### What is automatic and what is not

| Module | Automatic on the classpath | Needs one line from you |
|---|---|---|
| audit | Audit entry for every LLM call of models the framework builds (quarkus-langchain4j and the LangChain4j Spring starters attach `ChatModelListener` beans) | Attach `CasehubAgentListener` to your root agent; for a model you build yourself, add the `CasehubChatModelListener` bean to its `.listeners(...)` |
| tenancy | `ChatMemoryStore`, `EmbeddingStore`, `ContentRetriever` beans become tenant-isolated | — |
| governance | Replaces the audit agent listener with one that also records trust | Attach the listener to your root agent (same line as audit) |
| hybrid-search | The bean `casehubHybridRetriever` exists | Inject it by name and set the corpora property |
| crag | Your `ContentRetriever` bean is graded and filtered, when a `RelevanceEvaluator` bean exists | — |

LangChain4j has no global registry for agent listeners, so the agent listener must be attached to
an agent. It is inherited by all sub-agents, so attach it once, at the root:

```java
// Plain LangChain4j
AgenticServices.agentBuilder(MyAgent.class).chatModel(model).listener(casehubAgentListener).build();

// quarkus-langchain4j: a static supplier on the agent interface
@AgentListenerSupplier
static AgentListener listener() {
    return Arc.container().instance(CasehubAgentListener.class).get();
}
```

---

## Module Reference

### audit — audit trail for LLM calls and agents

**What you get**

- One entry per LLM call: `AI_CHAT_COMPLETION` with model, input/output/total tokens, latency and
  finish reason, or `AI_CHAT_ERROR` with the error class.
- For agents, a causal chain: `AGENT_INVOCATION_STARTED` → `AGENT_INVOCATION_COMPLETED` or
  `AGENT_INVOCATION_FAILED`, and `AGENT_TOOL_EXECUTED` for tool calls. Each entry points at the
  entry that caused it; a sub-agent's STARTED entry points at its parent's.
- Entries are written to the CaseHub ledger (`LedgerAppender`) when a `LedgerAppender` bean and a
  `CurrentPrincipal` bean exist. Otherwise they are logged at INFO. A startup log line says which.

**What is never recorded:** prompt text, completion text, error messages (provider errors often quote either), stack traces. Errors are recorded by class only.

**Good to know**

- An audit failure never breaks the LLM or agent call; it is logged at WARN and the entry goes to
  the log instead of the ledger.
- Without a tenant (`CurrentPrincipal.tenancyId()` blank) an entry is logged, not written to the
  ledger — the ledger is never written without a tenant.
- Lineage state is dropped as soon as no invocation is open, and on suspension.
- Lineage assumes agents sharing one memory ID nest. Agents running **in parallel** under the same
  memory ID may be chained to a sibling instead of their true parent.
- Not included: cost estimates (there is no pricing source) and the EU AI Act
  `ComplianceSupplement` (the ledger's append API has no slot for it yet).
- To write entries somewhere else, define your own `AuditEntryWriter` bean; it replaces the default.

**Artifacts:** `casehub-langchain4j-audit` (Quarkus), `casehub-langchain4j-audit-spring` (Spring Boot)

### tenancy — tenant isolation for stores and retrievers

**What it wraps:** the application's own `ChatMemoryStore`, `EmbeddingStore<TextSegment>` and
`ContentRetriever` beans. Your implementation (Redis, PostgreSQL, Qdrant, in-memory) stays inside
the decorator.

**What you get**

- `ChatMemoryStore`: the delegate sees the memory ID `<tenant>::<memoryId>`, so two tenants using
  the same memory ID never share a conversation.
- `EmbeddingStore`: every stored segment is tagged with the metadata key `casehub_tenant_id`
  (overwriting any value the caller supplied); every search and every filter-based removal is
  restricted to the current tenant.
- `ContentRetriever`: retrieved content not tagged with the current tenant is dropped — including
  untagged content.

The tenant comes from `CurrentPrincipal.tenancyId()` on every call.

**Fails closed**

| Situation | Behaviour |
|---|---|
| No `CurrentPrincipal` bean at all | Decorators pass through unchanged, and a WARN is logged for every wrapped store — this is the one case that does **not** fail closed |
| Principal present, tenant null or blank | `TenantContextMissingException` — no unscoped access |
| Tenant contains `:` | `TenantContextMissingException` (it would make the scoped memory ID ambiguous) |
| `isCrossTenantAdmin()` is true | No bypass — still scoped to the principal's tenant |

**Limits you should know**

- Embeddings added without a `TextSegment` (`add(Embedding)`, `add(String, Embedding)`,
  `addAll(List<Embedding>)`) cannot carry a tenant tag and throw `UnsupportedOperationException`
  while a tenant is active.
- `remove(String id)` and `removeAll(Collection<String> ids)` throw while a tenant is active: an
  embedding ID carries no tenant. Use `removeAll(Filter)`, which is tenant-scoped.
- `addAll(ids, embeddings, segments)` with IDs you choose is an upsert in most stores: an ID another
  tenant already used replaces that tenant's entry. On a shared store let the store generate IDs.
- The delegate `ChatMemoryStore` receives a `String` memory ID (`<tenant>::<memoryId>`), even when
  your code passes a `Long` or `UUID`.
- Content stored before the module was added has no tenant tag and becomes invisible once a tenant
  is active.
- The delegate store must support metadata filtering.
- Spring: a wrapped bean can only be injected by its interface, not by its concrete class.
- Quarkus: the application's own bean stays reachable through its qualifier (for example
  `@Named`), and injecting it by its concrete class bypasses the decorator. If several beans of a type could be the unqualified one, the module refuses to guess
  and fails on first use — wrap each with its `TenantIsolating*` decorator yourself.

**Artifacts:** `casehub-langchain4j-tenancy` (Quarkus), `casehub-langchain4j-tenancy-spring` (Spring Boot)

### governance — trust and an approval gate for tool calls

**What you get**

- Everything the audit agent listener records — governance replaces that listener rather than
  running beside it, so there is one lineage.
- The agent's current trust score on its STARTED entry (`trustScore`), read from the ledger's
  `TrustScoreSource`.
- An outcome for every invocation, recorded through the ledger's `OutcomeRecorder`: `SOUND` when
  the invocation completes, `FLAGGED` when it fails. Agents are identified as `agent:<name>`.

Trust is active when `TrustScoreSource` and `OutcomeRecorder` beans exist; otherwise the listener
records lineage only. Recording an outcome also needs a tenant. Outcomes name the attestor
`system:casehub-langchain4j`, so they do not depend on the ledger's default-attestor setting.

Trust scores are recorded, not used to choose between agents.

#### Approval gate for tool calls

Risky actions are tool calls, so the gate sits around an agent's tools. Wrap them when you build
the agent:

```java
@Inject OversightToolGate gate;

AgenticServices.agentBuilder(Treasurer.class)
    .chatModel(model)
    .tools(gate.forAgent("treasurer").wrap(new PaymentTools()))
    .build();
```

Every call of a wrapped tool is classified by your engine risk rules — the `ActionRiskClassifier`
beans qualified `@RiskClassifier`, the same rules engine applies to case workers. Give a tool the
action type those rules know:

```java
@Tool("Freezes an account")
@GatedAction("account.freeze")          // without it, the tool name is the action type
public String freezeAccount(@P("accountId") String accountId) { ... }
```

Arguments reach the classifier by parameter name, so a rule that reads `amount` needs a parameter
called `amount`.

When a rule requires approval, the tool **does not run**. The model receives a result starting with
`NOT PERFORMED:` that names the reason and an approval request — a casehub-work WorkItem for the
rule's approver groups. Once a human completes that WorkItem, the **same** call (same tool, same
arguments, same tenant) runs **once**; calling it again needs a new approval.

| WorkItem status | What the next identical call does |
|---|---|
| none yet, or `EXPIRED` / `FAULTED` / `ESCALATED`, or approved and already used | opens a new request, refused |
| `PENDING`, `ASSIGNED`, `IN_PROGRESS`, `DELEGATED`, `SUSPENDED` | refused: still pending |
| `REJECTED`, `CANCELLED`, `OBSOLETE` | refused: rejected (no new request) |
| `COMPLETED`, not used yet | runs the tool, marks the request used |

**Refused when in doubt.** A call that needs approval is refused, never run, when there is no
tenant, a classifier fails, the WorkItem service is unavailable, the rule names no fixed approver
group, or the rule needs several approvers (quorum). Arguments are read strictly — duplicate keys,
trailing content or invalid JSON refuse the call — and numbers keep their exact value, so an
approval matches exactly the arguments the tool receives.

Only WorkItems the gate created for that exact call count as approvals (matching `callerRef`, an
`agent:` creator, the same approver groups as the current rule); a label added by hand does not.
The "used" mark is a label, so anyone allowed to remove WorkItem labels could re-arm a spent
approval — restrict label editing on these WorkItems in casehub-work.

| On the classpath / in the container | Behaviour |
|---|---|
| No `@RiskClassifier` beans | every wrapped call runs (INFO at startup) |
| Classifiers, no `WorkItemApi` bean (Spring: and no `work.url`) | calls needing approval are refused (WARN at startup) |
| Classifiers + `WorkItemApi`, no `CurrentPrincipal` | calls the rules let through run; calls needing approval are refused (WARN at startup and per call) |
| Classifiers + `WorkItemApi` + `CurrentPrincipal` | full gate |

Quarkus: the governance module injects the `@RiskClassifier` beans and `WorkItemApi`, so they are
never removed by ArC as unused.

**Spring Boot:** casehub-work provides `WorkItemApi` only for Quarkus today
([casehubio/work#436](https://github.com/casehubio/work/issues/436)). A Spring application can
define its own `WorkItemApi` bean, or point the gate at a running casehub-work service:

```properties
casehub.langchain4j.governance.work.url=https://work.example.com
casehub.langchain4j.governance.work.token=${WORK_TOKEN}
casehub.langchain4j.governance.work.tenancy-id=acme
```

casehub-work takes the tenant from the token, so one token serves one tenant: calls for any other
tenant are refused. For several tenants, define a `WorkTokenProvider` bean instead of `token` and
`tenancy-id`:

```java
@Bean
WorkTokenProvider workTokens(MyTokenService tokens) {
    return tenancyId -> tokens.serviceTokenFor(tenancyId);   // Optional<String>
}
```

- A `WorkItemApi` bean wins over `work.url`.
- `work.url` without a token (neither `token` + `tenancy-id` nor a `WorkTokenProvider` bean) fails startup,
  and so does `work.url` without `casehub-work-api` on the classpath.
- A plain `http://` URL to a host other than loopback logs a WARN at startup: the token travels
  unencrypted. Use `https`.
- Any failure of the service (an error status, a timeout after `work.timeout`, default `10s`, no
  connection, or a response the gate cannot read) refuses the call; there are no retries.
- The gate cannot check a returned WorkItem's tenant (casehub-work does not expose it), so isolation
  rests on each token belonging to the right tenant.

**Audit:** every gate decision is an `AGENT_TOOL_GATED` entry (`pending`, `rejected`, `approved`,
`unchecked`) in the agent's lineage, without the tool arguments. A refused call's
`AGENT_TOOL_EXECUTED` entry carries `performed = false`.

**Known limits:** two identical calls on different nodes can both use one approval (one node is
safe); an approved call must be retried with identical arguments; tools added to an agent without
`wrap(...)` are not gated; an `AgentListener` still cannot stop an agent — only the tool gate can.

**Artifacts:** `casehub-langchain4j-governance` (Quarkus), `casehub-langchain4j-governance-spring` (Spring Boot)

### hybrid-search — neocortex hybrid retrieval as a `ContentRetriever`

**What it provides:** a `ContentRetriever` backed by neocortex's pipeline — SPLADE sparse
embeddings, dense embeddings, Reciprocal Rank Fusion and optional reranking, all configured in
neocortex. It exists because LangChain4j has acknowledged the gap
([langchain4j#4087](https://github.com/langchain4j/langchain4j/issues/4087)).

**Opt-in by design.** Hybrid search replaces a retriever, so the bean never competes with your
own: an unqualified `ContentRetriever` injection is unaffected.

```java
// Quarkus
@Inject @HybridSearch ContentRetriever retriever;            // or @Named("casehubHybridRetriever")

// Spring Boot
@Autowired @Qualifier("casehubHybridRetriever") ContentRetriever retriever;
```

Each query searches the configured corpora of the **current tenant**. Results carry the relevance
score (`ContentMetadata.SCORE`) and the segment metadata `source_document_id`, `relevance_grade`
and `casehub_tenant_id`.

**Needs:** a neocortex `CaseRetriever` bean, the corpora property, and a `CurrentPrincipal` to
supply the tenant. A missing piece is reported on first use, not at startup.

**Artifacts:** `casehub-langchain4j-hybrid-search` (Quarkus), `casehub-langchain4j-hybrid-search-spring` (Spring Boot)

---

### crag — Corrective RAG quality filter for any retriever

**What it wraps:** your `ContentRetriever` bean — pgvector, Qdrant used directly, web search, SQL,
anything.

**What you get:** before the model sees a retrieval, every content is graded CORRECT / AMBIGUOUS /
INCORRECT by neocortex's `RelevanceEvaluator`:

- INCORRECT content is removed — an empty list is a valid answer when nothing is relevant;
- CORRECT content comes before AMBIGUOUS, in the retriever's order within each grade;
- each surviving content carries `relevance_grade` in its segment metadata and, when the evaluator
  gives a finite score, `ContentMetadata.RERANKED_SCORE`;
- each retrieval publishes a `CragRetrievalQuality` event (a CDI event in Quarkus, an application
  event in Spring) with the counts per grade.

**You bring the evaluator.** Add neocortex's `casehub-neocortex-rag-crossencoder` or define your own
`RelevanceEvaluator` bean — exactly one; several fail with a clear error. Thresholds belong to the
evaluator and must be calibrated for its model. The cross-encoder evaluator reads the content
text and works with any retriever. The ColBERT evaluator grades only from the retriever's
`ContentMetadata.SCORE`, so it is meaningful only when that score is a ColBERT score; content
without a score is sent with a NaN score and comes back AMBIGUOUS (kept).

| Situation | Behaviour |
|---|---|
| No `RelevanceEvaluator` bean | Retrievers are not wrapped; a WARN (Spring: per retriever bean at startup; Quarkus: when the retriever is first used) |
| Several `RelevanceEvaluator` beans | Clear error (Spring: at startup; Quarkus: when the retriever is first used) |
| Every content already carries CORRECT or AMBIGUOUS (e.g. hybrid-search behind neocortex's CRAG) | Returned untouched, not graded twice |
| The evaluator fails or returns a malformed answer | Content returned **unfiltered**, each marked `relevance_grade = UNGRADED`; a WARN; the quality event has `evaluated = false` |

**No search expansion.** neocortex's own CRAG asks for more results when too few survive;
LangChain4j's `ContentRetriever` has no way to ask for more, so this module only filters and orders.

**Artifacts:** `casehub-langchain4j-crag` (Quarkus), `casehub-langchain4j-crag-spring` (Spring Boot)

---

### tracking — retrieval tracking and analytics for any retriever

**What it wraps:** your `ContentRetriever` bean, outermost — after tenancy and CRAG, so it records
what the model actually receives.

**What you get:** every retrieval is recorded into neocortex's `RetrievalTracker` — query text,
tenant, corpus, and the returned documents with their scores (re-ranked score, else retrieval score,
else `0.0`). Each returned content carries the retrieval ID in its segment metadata `retrieval_id`,
and each recorded retrieval is published as neocortex's `RetrievalRecorded` (a CDI event in Quarkus,
an application event in Spring). Tracking never changes what the retriever returns and never fails a
retrieval: a tracking error is logged and the retrieval is returned as is.

**You bring the tracker.**

- **Quarkus:** add `io.casehub:casehub-neocortex-rag-tracking` and set
  `casehub.rag.tracking.sqlite.path` (it has no default; neocortex fails startup without it).
- **Spring Boot:** add `io.casehub:casehub-neocortex-rag-tracking-spring` and set
  `casehub.rag.tracking.sqlite.path` (without it no tracker bean is created). Or declare your own
  `RetrievalTracker` bean; neocortex's then backs off.

Exactly one tracker; several fail with a clear error.

**Documents are identified by `source_document_id`** in the segment metadata — set it when you
ingest (`Metadata` on the `Document` or `TextSegment`). Content without it is returned to the model
but not recorded (one WARN). hybrid-search results already carry it.

```java
List<Content> contents = retriever.retrieve(Query.from("How do I reset a password?"));
String retrievalId = contents.get(0).textSegment().metadata().getString("retrieval_id");
tracker.feedback(retrievalId, "doc-42", RetrievalOutcome.HIGHLY_RELEVANT);

CorpusRef corpus = new CorpusRef("acme", "default");   // tenant, casehub.langchain4j.tracking.corpus
Map<String, DocumentStats> stats = RetrievalAnalyzer.documentStats(tracker, corpus, since, until);
List<QueryQualitySignal> zeroHits = RetrievalAnalyzer.zeroHitQueries(tracker, corpus, since, until);
```

| Situation | Behaviour |
|---|---|
| No `RetrievalTracker` bean | Retrievers are not wrapped; an INFO |
| Several `RetrievalTracker` beans | Clear error (Spring: at startup; Quarkus: when the retriever is first used) |
| No `CurrentPrincipal` bean | Recorded under tenant `default` (one INFO) |
| A principal without a tenancy ID | Not recorded (one WARN) — never under another tenant |
| An empty retrieval | Recorded with no documents — it shows up in `RetrievalAnalyzer.zeroHitQueries` |
| Content returned but none has `source_document_id` | Not recorded (an empty record would read as a false zero-hit) |
| Already recorded upstream (`retrieval_id` or neocortex's `_trackingId` on any content) | Not recorded again; `_trackingId` is copied to `retrieval_id` |

**Augmentors that rewrite the question.** A `RetrievalAugmentor` with a `QueryTransformer`
(`ExpandingQueryTransformer`, `CompressingQueryTransformer`, a HyDE or step-back transformer of your
own — see the [query rewriting recipe](query-rewriting.md)) calls the retrievers once per rewritten query. Tracking therefore also wraps your
`RetrievalAugmentor` bean: each question is recorded **once**, under the user's message text, with
the contents after aggregation — the retrievers inside stand down. When the augmentor's retrievers are
tracked beans, an augmentation that calls none of them (a router that skips retrieval for small
talk) is not recorded, so it cannot read as a zero-hit question; when no `ContentRetriever` bean is
tracked (retrievers built inline, EasyRAG), every empty augmentation is recorded as zero-hit. Spring wraps every `RetrievalAugmentor` bean. On Quarkus the module is an
extension: at build time it wraps the `RetrievalAugmentor` that quarkus-langchain4j's default lookup
finds — the one `@Default` augmentor bean (a class or a `@Produces` method), or EasyRAG's when
EasyRAG creates one (it does not when you declare any augmentor or augmentor supplier) — and,
at runtime, the augmentor a `Supplier<RetrievalAugmentor>` bean hands out
(`@RegisterAiService(retrievalAugmentor = MySupplier.class)`). With no `@Default` augmentor, or
several, nothing changes for your AI services. The retrieval ID reaches you in the AI service's
sources (`Result.sources()`). An augmentor that is not covered — built inline, qualified, another
extension's synthetic bean, or a Quarkus supplier class without a scope — is wrapped by hand:

```java
RetrievalAugmentor augmentor = new TrackingRetrievalAugmentor(
        DefaultRetrievalAugmentor.builder().queryTransformer(expanding).contentRetriever(retriever).build(),
        tracker, "default", () -> principal.tenancyId(), event -> {});
```

A transformer must keep the query's metadata (`Query.from(text, query.metadata())`, as LangChain4j's
own transformers do): queries built without it lose the marker, and each one is recorded at the
retriever under its rewritten text. Contents already recorded by neocortex (hybrid-search) keep
their own ID; the rest of the question's contents are recorded. CRAG grades each retrieval against
the query that retrieved it — for a compressing transformer that is the standalone question, which
is what you want.

**Known limits:** one corpus name (`casehub.langchain4j.tracking.corpus`, default `default`) for
every wrapped retriever; `maxResults` in the record is the number of contents returned
(`ContentRetriever` has no requested limit); a missing score is recorded as `0.0`. The hybrid-search
bean is not wrapped, because it searches its own corpora: neocortex's own tracking records it under
the corpora it actually searched — set `casehub.rag.tracking.enabled=true` with
`casehub-neocortex-rag-tracking` (Quarkus) or `casehub-neocortex-rag-tracking-spring` (Spring Boot).

**Stamping and de-duplication.** `retrieval_id` is part of the segment metadata, and LangChain4j
compares contents including their metadata. In a pipeline that retrieves several times per question
(a query-expanding transformer or a query router with `DefaultContentAggregator`), the same passage
from two retrievals carries two retrieval IDs and is no longer merged: the model can receive it more
than once. A single retrieval per question is unaffected. For multi-retrieval pipelines, wrap the
aggregator in `RetrievalIdAwareContentAggregator`: it merges passages while ignoring `retrieval_id`
and `_trackingId`, then gives each returned passage the IDs of the first retrieval it appeared in
(feedback for a merged passage goes to that retrieval).

```java
DefaultRetrievalAugmentor.builder()
    .queryTransformer(expandingTransformer)
    .contentRetriever(trackedRetriever)
    .contentAggregator(new RetrievalIdAwareContentAggregator(new DefaultContentAggregator()))
    .build();
```

**Artifacts:** `casehub-langchain4j-tracking` (Quarkus), `casehub-langchain4j-tracking-spring` (Spring Boot)

### simulation — deterministic, corpus-driven tests for AI services

**What it does:** answers your AI services' model calls from a versioned corpus instead of a real
LLM (**replay**), and records real traffic into that corpus during development (**capture**). Built
on CaseHub platform's simulation runtime — its strategies, profiles and overlays.

**Nothing happens unless you set the mode.** Unlike the other modules, simulation is never
classpath-activated: a silently replaced production model would be an incident.

| `casehub.langchain4j.simulation.mode` | Effect |
|---|---|
| `off` (default) | Nothing is registered or replaced |
| `replay` | The default `ChatModel` and `StreamingChatModel` answer from the corpus (Spring Boot: every such bean) |
| `capture` | Real models run unchanged; every successful exchange is appended to the capture file |

In Quarkus the mode is read at build time (set it in the test profile or `%test.` config); in
Spring Boot at startup.

**Capture → replay workflow.** Run your app or tests once against the real model with
`mode=capture` and `capture-file=src/test/resources/simulation/captured.yaml`; then point a
platform `simulation.yaml` at that file and switch to `mode=replay`:

```yaml
# src/test/resources/simulation/simulation.yaml
methods:
  chat-model.chat:
    strategy: key
    corpus-files:
      - classpath:simulation/captured.yaml
```

```properties
casehub.langchain4j.simulation.mode=replay
casehub.langchain4j.simulation.config=classpath:simulation/simulation.yaml
```

A request the corpus cannot answer fails with `ChatSimulationMissException`, naming the key — replay
never calls a real model.

**The corpus.** One record per model call, method `chat-model.chat`. Captured files hold the whole
request; hand-written entries may be shorter:

```yaml
chat-model.chat:
  - input:
      messages:
        - { role: SYSTEM, text: "You are a banking assistant." }
        - { role: USER, text: "What is the balance for account acc-100?" }
      tools: [getBalance]
    output:
      text: "The balance for account acc-100 is £3,245.00"
  - input:
      messages:
        - { role: USER, text: "Transfer £500 from acc-100 to acc-200" }
    output:
      toolCalls:
        - { id: call-1, name: transfer, arguments: '{"from":"acc-100","to":"acc-200","amount":500}' }
```

Roles are `SYSTEM`, `USER`, `AI` (with `toolCalls`) and `TOOL` (with `toolCallId`, `toolName`,
`text`); `arguments` may be a JSON string or a YAML map. Output takes `text`, `toolCalls`,
`finishReason` and `tokenUsage: { input, output }`.

**Keys.** `casehub.langchain4j.simulation.key=conversation` (default) keys a record on the whole
conversation — every message, tool call and result, and the tools offered — so multi-turn replay is
exact. `last-user-message` keys on the last user message only, for hand-written corpora that leave
out the history. Both replace UUIDs and ISO timestamps with placeholders. Entries without a `key`
get one computed; an explicit `key` is used as written.

**Strategies.** `strategy: key` is the one that matches on the request. `seq`, `replay` and `rand`
are accepted for scripted or load tests but ignore what was asked (`replay` returns the next recorded
answer). Nearest-match is not supported yet.

**Profiles and overlays.** Inject `ChatSimulation` (replay mode) to switch per test:
`pushProfile("name")` / `popOverlay(overlay)` / `popAll()`. A profile adds records; for a question
the base corpus already answers, key lookup returns the base answer. Overlays pushed on
`ChatSimulation.runtime()` directly must carry explicit keys.

**Plain Java tests:**

```java
ChatModel model = SimulatedChatModel.builder().config("classpath:simulation/simulation.yaml").build();
ChatModelListener capture = CapturingChatModelListener.toFile("target/captured.yaml", ChatKeys.conversation());
```

**Known limits:** hand-built models without listeners are not captured; Quarkus replay replaces the
default model only — `@ModelName` models still call the real provider, and startup logs a WARN naming
them; text-only messages (other content is rejected); streaming replay emits the whole text as one
partial response. Capture keeps a `<capture-file>.lock` next to the file so several writers (cached
test contexts, parallel forks) never lose records — add it to `.gitignore`.

**Artifacts:** `casehub-langchain4j-simulation` (Quarkus), `casehub-langchain4j-simulation-spring`
(Spring Boot), `casehub-langchain4j-simulation-core` (plain Java)

### cbr-memory — case-based reasoning: agents that learn from past cases

**What it does:** gives your AI services experience. Retain how problems were solved and how that
turned out; for a new question, retrieve the most similar past cases and show them to the model;
record how each case turned out so its confidence follows reality. Built on neocortex's CBR
(`CbrRecordStore`), the memory CaseHub's engine uses for case routing. It is not chat memory: chat
memory remembers what was said, case memory remembers what worked.

**You bring the store and the features.**

- A neocortex `CbrRecordStore` bean: `casehub-neocortex-memory-cbr-inmem` (tests, dev),
  `-memory-cbr-jpa` / `-memory-cbr-spring-jpa` (PostgreSQL), `-memory-qdrant` (vectors), or your own.
- A `CaseFeatureExtractor` bean: the features a query is compared on, as CaseHub engine declares them.
  It sees the query text and LangChain4j metadata, so structured values your AI service passes as
  `InvocationParameters` can become features. No features → no retrieval.

```java
@Produces
CaseFeatureExtractor supportFeatures() {
    return query -> {
        InvocationParameters params = query.metadata().invocationParameters();
        return Map.of(
                "category", new FeatureValue.StringVal(params.get("category")),
                "amount", new FeatureValue.NumberVal(params.<Double>get("amount")));
    };
}
```

Optionally declare a `CbrRecordSchema` bean (typed fields, ranges, similarity specs); otherwise an
empty schema is registered for the case type.

**Similarity.** In-memory, JPA and Spring JPA stores compare declared features only (a text feature
matches exactly). Semantic similarity of the question text needs a store that embeds it (Qdrant) and
`casehub.langchain4j.cbr.retrieval-mode=HYBRID`; `vector-weight` balances text against features.

**Add the retriever to your RAG.** It is never wired in for you — past cases in every prompt change
model behaviour. Quarkus: `@Identifier("caseMemory") ContentRetriever`; Spring Boot: the
`caseMemoryRetriever` bean (not a default autowire candidate — inject it with
`@Qualifier("caseMemoryRetriever")`). Alongside your document retriever:

```java
RetrievalAugmentor augmentor = DefaultRetrievalAugmentor.builder()
        .queryRouter(new DefaultQueryRouter(documentRetriever, caseMemoryRetriever))
        .build();
```

Each case reaches the model as

```text
Similar past case (similarity 0.87):
Problem: Card payment declined at checkout
Solution: retry the payment with 3-D Secure
Outcome: resolved
```

(a custom `CaseFormatter` changes the text). Segment metadata: `cbr_case_id`, `cbr_score`,
`casehub_tenant_id`; there is no `source_document_id` — cases are not documents.

**Retain and learn.** Inject `CaseMemory`:

```java
String caseId = caseMemory.retain(problem, solution, "resolved", 0.7, features);         // returns the case id
caseMemory.retain(problem, solution, "resolved", 0.7, features, userId);                 // erasable per user
caseMemory.recordOutcome(caseId, 1.0, "the customer paid on retry");                     // success rate in [0, 1]
```

`recordOutcome` moves the case's confidence toward the success rate; neocortex also replaces the
case's outcome text with `SUCCESS`, `PARTIAL` or `FAILURE`. Outcomes for one case are applied in order
within an application instance; stores ignore an outcome not newer than the last one, so outcomes
recorded at the same instant on different nodes can lose one. The case id is in each retrieved
content's `cbr_case_id`, so feedback on an answer can go to the cases it used.

**Tenancy and other modules.** Cases are stored and retrieved per tenant (`CurrentPrincipal`, else
`default`; a principal without a tenancy ID neither retrieves nor retains). In Spring Boot, tenancy
and CRAG wrap the case retriever like any other (the tenant metadata keeps tenancy from dropping
cases); tracking skips it. In Quarkus the qualified retriever is not wrapped by those modules.

**Without a store** nothing changes for your app: in Spring Boot no beans are created; in Quarkus the
beans exist but fail when used, naming the missing `CbrRecordStore` (neocortex's no-op store does not
count).

**Known limits:** one case type and domain per configuration (build more `CaseMemory` instances by
hand for more); semantic text similarity only with an embedding store; plan adaptation, ensembles and
retention jobs are used through `CbrRecordStore` directly.

**Artifacts:** `casehub-langchain4j-cbr-memory` (Quarkus), `casehub-langchain4j-cbr-memory-spring`
(Spring Boot), `casehub-langchain4j-cbr-memory-core` (plain Java)

### template — natural-language answers, typed results

**What it does:** your AI services answer in natural language that people and other agents can read,
and your code still gets a typed record. You describe each answer form as a template —
`I approve the transfer of ${amount} to account ${account}` — in a corpus file. The module matches the
model's answer against the templates (tolerating a polite wrapper around the sentence, inflection and,
optionally, new phrasings), turns the fields into a record, and reprompts the model with the expected
forms when its answer fits none of them. The same templates render values into sentences. Built on
platform's template registry. It is an alternative to JSON mode, not a wrapper around it.

**Templates.** A corpus file in platform's format:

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
```

Variables are `string` or `enum` (`{type: enum, values: [LOW, HIGH]}`), required unless
`required: false`.

**Typed results.** One `@Template` record per template; record component names are the variable
names. Several possible answers are a sealed interface:

```java
sealed interface Decision permits Approve, Reject {}
@Template("approve-transfer") record Approve(BigDecimal amount, String account) implements Decision {}
@Template("reject-transfer")  record Reject(String reason) implements Decision {}
```

Components may be `String`, an enum (matched by name, any case), `int`, `long`, `double`, `boolean`
(also `yes`/`no`), their boxed forms, `BigDecimal` or `BigInteger`. Numbers accept currency symbols
and commas as thousands separators (`£5,000`); a dot is the decimal point. Scaling (`5k`), decimal
commas (`1,5`) and exponents (`1e3`) are rejected, never guessed. A record that
does not fit its template fails on first use with `IllegalStateException`.

**The AI service returns `String`.** Attach the guardrail and bind the answer:

```java
interface Approver {
    @SystemMessage("You review payment transfers. {{forms}}")
    String review(@V("forms") String forms, @UserMessage String request);
}

Approver approver = AiServices.builder(Approver.class)
        .chatModel(model)
        .outputGuardrails(new TemplateOutputGuardrail<>(answers, schemas, "payments", Decision.class))
        .build();

String answer = approver.review(schemas.describe("payments"), request);
Decision decision = answers.bind("payments", answer, Decision.class);   // succeeds after the guardrail
```

Do not declare the record as the method's return type: LangChain4j then adds JSON format
instructions to the prompt (or switches the model to a JSON schema), and rejects a sealed interface
outright. `schemas.describe("payments")` is the paragraph listing the expected sentences
("Answer with exactly one of these sentences, filling in the placeholders: …"); the guardrail sends
the same list when it reprompts, and the field and value when a value does not convert. When
LangChain4j's retry budget is used up the call fails with `OutputGuardrailException`.
`answers.tryBind(..)` and `TemplateExtractor` work on any text, without a guardrail.

**Rendering:** `renderer.render("payments", new Reject("the limit is exceeded"))` or
`renderer.render("payments", "approve-transfer", Map.of("amount", amount, "account", account))` — the
sentence goes into your prompt as an ordinary variable. Nothing replaces LangChain4j's prompt
templating.

**Adaptive tier (opt-in).** With `casehub.langchain4j.template.adaptive.enabled=true` a phrasing the
first two tiers miss is classified by a `ChatModel` (one call per new phrasing; accepted
classifications are cached and learned). `adaptive.seed-variations=true` also asks the model for
paraphrases of every pattern once at startup (one call per pattern). Without the flag nothing in this
module calls a model.

**Wiring.**

- **Quarkus:** platform's template registry bean is used as is; set `casehub.template.corpus-paths`
  (comma-separated, `classpath:` or file/directory). Inject `TemplateAnswers`, `TemplateSchemas`,
  `TemplateRenderer`, `TemplateExtractor`. The adaptive tier (build-time flag) replaces the registry
  and uses the default `ChatModel` bean. With quarkus-langchain4j, make your guardrail a subclass
  that is a CDI bean injecting `TemplateAnswers` and `TemplateSchemas` and name it in
  `@OutputGuardrails` (not covered by this repository's tests).
- **Spring Boot:** set `casehub.langchain4j.template.corpus-paths`; the same beans are created, each
  replaceable by your own. The adaptive tier uses the `ChatModel` bean named by `adaptive.chat-model`
  (or the only one). platform's Quarkus annotations come along on the classpath and stay inert.
- **Plain Java:** `TemplateRegistries.nlp(0.5)`, `readCorpus(..)`, `register(..)`, then the classes
  above.

A configured corpus path that does not exist fails startup; no corpus at all starts with a WARN, and
extracting against a namespace that was never loaded throws.

**Message formats.** Templates with `message-format` (ICU MessageFormat 2) need platform's
`casehub-platform-template-registry-mf2`: in Quarkus its resolver bean is picked up by platform's and
the adaptive registry alike; in Spring declare a `MessageFormatResolver` bean
(`new IcuMessageFormatResolver()`); in plain Java pass it with
`NlpComponents.defaults().withResolver(..)`. Without a resolver such a corpus is rejected at load.

**A default this module sets:** `template-core` ships
`casehub.template.language-families=en=svo` (as a MicroProfile Config default, overridden by your own
value). platform's registry fails Quarkus startup without the key (casehubio/platform#1043); with a
single matching strategy the value is ignored. If you add a second strategy family, set the key
yourself — otherwise every language maps to SVO instead of platform reporting the missing mapping.

**Known limits:** English out of the box (platform's SVO strategy); one answer yields one record (the
first sentence matching one of the expected templates); values are strings typed by your record; the adaptive tier costs model
calls; `QueryTransformer` integration is not provided yet; platform's template registry is still
being hardened (platform#981).

**Artifacts:** `casehub-langchain4j-template` (Quarkus), `casehub-langchain4j-template-spring`
(Spring Boot), `casehub-langchain4j-template-core` (plain Java)

## Configuration Reference

| Property | Default | Description |
|---|---|---|
| `casehub.langchain4j.governance.outcome-confidence` | `0.7` | Weight of one agent invocation as trust evidence, in `(0.0, 1.0]`. An invalid value fails startup in Spring, and when the listener is first looked up in Quarkus. |
| `casehub.langchain4j.governance.work.url` | — | Spring only: base URL of a remote casehub-work service for oversight-gate approvals, used when there is no `WorkItemApi` bean. |
| `casehub.langchain4j.governance.work.token` | — | Spring only: bearer token for that service; its principal must belong to `work.tenancy-id`. Not needed with a `WorkTokenProvider` bean. |
| `casehub.langchain4j.governance.work.tenancy-id` | — | Spring only: the tenant `work.token` belongs to; calls for other tenants are refused. |
| `casehub.langchain4j.governance.work.timeout` | `10s` | Spring only: per-request timeout for that service. |
| `casehub.langchain4j.hybrid-search.corpora` | — (required to use the retriever) | Comma-separated neocortex corpus names |
| `casehub.langchain4j.hybrid-search.max-results` | `10` | Most contents one retrieval returns |
| `casehub.langchain4j.tracking.corpus` | `default` | Corpus name recorded for every tracked retrieval |
| `casehub.langchain4j.simulation.mode` | `off` | `off`, `replay` or `capture` (build time in Quarkus) |
| `casehub.langchain4j.simulation.config` | — (required in replay) | Platform `simulation.yaml`: `classpath:`, `file:` or a path |
| `casehub.langchain4j.simulation.capture-file` | — (required in capture) | Corpus file capture writes: `file:` or a path |
| `casehub.langchain4j.simulation.key` | `conversation` | `conversation` or `last-user-message` |
| `casehub.langchain4j.cbr.case-type` | — (required with a store) | Case type cases are stored and retrieved under |
| `casehub.langchain4j.cbr.domain` | `solution` | neocortex memory domain |
| `casehub.langchain4j.cbr.top-k` | `3` | Most cases one retrieval returns |
| `casehub.langchain4j.cbr.min-similarity` | `0.0` | Cases scoring below are left out |
| `casehub.langchain4j.cbr.retrieval-mode` | `FEATURE_ONLY` | `HYBRID` adds question-text similarity (stores that embed it) |
| `casehub.langchain4j.cbr.vector-weight` | `0.5` | Weight of text similarity in `HYBRID` |
| `casehub.template.corpus-paths` | — | Quarkus: template corpus files (platform's key), comma-separated `classpath:`/file/directory; a missing entry fails startup |
| `casehub.template.score-threshold` | `0.5` | Quarkus: platform's minimum match score |
| `casehub.langchain4j.template.corpus-paths` | — | Spring: template corpus files, as above |
| `casehub.langchain4j.template.score-threshold` | `0.5` | Spring: minimum match score |
| `casehub.langchain4j.template.adaptive.enabled` | `false` | Adaptive LLM tier (build time in Quarkus) |
| `casehub.langchain4j.template.adaptive.chat-model` | the only `ChatModel` | Spring: bean name of the classifying model |
| `casehub.langchain4j.template.adaptive.confidence-threshold` | `0.8` | Lowest classification confidence accepted |
| `casehub.langchain4j.template.adaptive.seed-variations` | `false` | Seed paraphrases of every pattern at startup |
| `casehub.langchain4j.template.adaptive.cache.positive-ttl` / `negative-ttl` / `max-entries` | `24h` / `1h` / `10000` | Classification cache |

audit and tenancy have no configuration.

Quarkus only: the audit and governance modules inject the beans they use (`LedgerAppender`,
`CurrentPrincipal`, `TrustScoreSource`, `OutcomeRecorder`, `@RiskClassifier ActionRiskClassifier`,
`WorkItemApi`), so ArC never removes them as unused — no `quarkus.arc.unremovable-types` entries
are needed. This makes `casehub-ledger-api`, `casehub-platform-api`, `casehub-engine-api` and
`casehub-work-api` required dependencies of those Quarkus modules.

---

## Graceful Degradation

A missing CaseHub dependency never fails startup.

| Module | With CaseHub ledger / identity | Without |
|---|---|---|
| audit | Ledger entries | Logged at INFO |
| tenancy | Tenant-isolated stores | Passes through unchanged (no `CurrentPrincipal` bean) |
| governance | Lineage + trust score + outcomes | Lineage only |
| hybrid-search | Hybrid retrieval | Clear error on first use — it is an implementation, not a decorator |
| crag | Graded, filtered retrieval (needs a `RelevanceEvaluator`) | Retrievers left unwrapped, with a WARN |
| tracking | Recorded retrievals (needs a `RetrievalTracker`) | Retrievers left unwrapped, with an INFO |

---

## Combining Modules

- **audit + governance:** governance replaces the audit agent listener; attach one listener.
- **tenancy + hybrid-search:** hybrid results are tagged with the tenant, so the tenancy content
  filter accepts them.
- **tenancy + crag:** CRAG wraps the tenant filter — CRAG(Tenancy(your retriever)) — so other
  tenants' content never reaches the evaluator.
- **tracking + crag + tenancy:** Tracking(CRAG(Tenancy(your retriever))) — the record holds only the
  current tenant's content that survived CRAG.
- **Your own `@Alternative` `ContentRetriever` (Quarkus):** keep its priority below 100. tenancy
  wraps at 100, crag at 200 and tracking at 300; an application alternative above any of them is
  injected without that decorator (each module logs a WARN when that happens).
- **crag + hybrid-search:** in Spring the hybrid bean is wrapped too; results already graded by
  neocortex's CRAG are passed through, not graded again. In Quarkus only the unqualified retriever
  is wrapped.
- **tenancy + your own retriever:** content your retriever returns must carry `casehub_tenant_id`,
  or it is dropped. Content stored through a tenant-isolated `EmbeddingStore` already does.

---

## Examples

Runnable, offline examples live in the `examples` module, each with a test:

- `AuditExample` — one chat call produces one `AI_CHAT_COMPLETION` entry.
- `TenancyExample` — an ordinary `ChatMemoryStore` producer becomes multi-tenant; two tenants use
  the same conversation ID and never see each other.
- `QueryRewritingExample` — multi-query and HyDE augmentors that record each question once and
  merge passages several queries found ([recipe](query-rewriting.md)).
- `SimulationExample` — capture a model's answer into a corpus file, then replay it offline.
- `CaseMemoryExample` — retain two support cases, retrieve the closer one, record an outcome.
- `TemplateExample` — an off-form answer is reprompted, the accepted one is bound to a sealed `Decision`.

```bash
mvn test -pl examples -am
```
