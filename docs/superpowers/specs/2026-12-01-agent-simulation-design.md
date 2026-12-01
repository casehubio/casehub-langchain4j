# Agent Simulation — Design

**Issue:** #41 (epic #35) · **Chapter:** C32 · **Date:** 2026-12-01

## Intent

LangChain4j applications test their AI services with hand-written Mockito mocks of `ChatModel`, or
not at all. This module gives them deterministic, corpus-driven tests instead: a `ChatModel` that
answers from a versioned prompt→response corpus, and a capture mode that records real LLM traffic
during development so the same exchanges replay in CI. It bridges platform's simulation framework
(`SimulationRuntime`, strategies, profiles, overlays), so LangChain4j developers get the same
simulation CaseHub itself uses.

Why it matters to the roadmap (#32, #35): it is a community draw — testing infrastructure that
LangChain4j does not have (D8: different category).

## Goals

- `SimulatedChatModel` (and `SimulatedStreamingChatModel`) answering from a corpus through platform's
  `SimulationRuntime`, with platform's strategies (key lookup, sequential, recorded replay, random),
  profiles and per-test overlays. Nearest-match is deferred (see Non-goals).
- **Capture:** record each real exchange (request + response) into a YAML corpus file that replay
  reads without editing.
- Replay faithful enough for agents: multi-turn conversations and tool calls reproduce exactly.
- Quarkus and Spring Boot wiring, plus a plain-Java builder for tests without a framework.

## Non-goals

- Simulating other LangChain4j SPIs (embedding models, retrievers, moderation, image models).
- Editing tools for corpora (merge, prune, re-key); the file is plain YAML.
- Capturing models the application builds by hand without listeners (documented limit).
- Generating corpora with an LLM (platform's `simulation-testing` populator is out of scope).
- Nearest-match in v1: platform's `NearestMatchStrategy` needs a scorer for the method, and the only
  declarative one (`RecordFieldScorer`) compares top-level fields — meaningless for a message list. A
  LangChain4j-specific scorer is a follow-up. *(builder-check call)*
- Sharing a `SimulationRuntime` the application already has (platform's Quarkus `simulation-config`):
  platform seeds its corpus without computing keys, so keyless records would never match. v1 always
  builds its own runtime from its own config. *(builder-check call)*

## Anti-goals

- **Never replace a production model by being on the classpath.** The module is inert unless the
  mode is set. Unlike the other modules here, activation is explicit — a silent swap of the real
  model would be a production incident.
- **Never fall through to the real model in replay.** A missing corpus entry is a clear failure
  naming the key, never a real LLM call (a CI run must not spend tokens or depend on the network).
- No new corpus engine: strategies, profiles and overlays stay platform's.

## Constraints

- LangChain4j 1.19.0, Quarkus 3.39.3, Spring Boot 4.1.1; three-module pattern
  (`simulation-core`, `simulation`, `simulation-spring`), BOM entries.
- Platform modules used: `casehub-platform-simulation-api`, `-simulation-core` (pulls `-simulation-inmem`
  and `yaml-core`), `-simulation-config-core` (YAML loading). All plain Java.
- Corpus format decided in conversation: **option B** — a LangChain4j-native method
  `chat-model.chat` (not platform's `agent-provider.invoke`), in platform's YAML structure.

## Approaches

| | Approach | Trade-off |
|---|---|---|
| **A (chosen)** | Full bridge to platform `SimulationRuntime`; this module adds the LangChain4j mapping, key extraction, the capture writer and framework wiring | All strategies, profiles and overlays for free; matches #41; depends on platform simulation modules and their API churn |
| B | Own lightweight engine (own YAML, key-lookup + sequential) | No platform dependency; not the bridge #41 asks for, duplicates strategies, corpora diverge from CaseHub |
| C | Platform `simulation-api` contracts only, own strategies | Keeps the coupling, loses the ready strategies and profiles |

Chosen by the owner: **A**.

## What was decided

### Modes

`casehub.langchain4j.simulation.mode` = `off` (default) | `replay` | `capture`.

- **off** — nothing is registered or wrapped.
- **replay** — the application's default `ChatModel` and `StreamingChatModel` answer from the corpus.
- **capture** — real models run unchanged; every exchange is appended to the capture file.

### The corpus method and its records

Qualified name `chat-model.chat`. One record = one model call.

**Input** (`ChatSimulationInput`, a record; YAML form shown):

```yaml
input:
  messages:                       # the full request, in order, system message included
    - role: SYSTEM
      text: "You are a banking assistant."
    - role: USER
      text: "What is the balance for account acc-100?"
    - role: AI                    # an earlier assistant turn, possibly with tool calls
      toolCalls:
        - { id: call-1, name: getBalance, arguments: '{"account":"acc-100"}' }
    - role: TOOL
      toolCallId: call-1
      toolName: getBalance
      text: "3245.00"
  tools: [getBalance, transfer]   # names of the tool specifications offered
```

**Output** (`ChatSimulationOutput`):

```yaml
output:
  text: "The balance for account acc-100 is £3,245.00"
  toolCalls: []                   # or [{ id, name, arguments }] when the model calls a tool
  finishReason: STOP              # optional
  tokenUsage: { input: 42, output: 12 }   # optional
```

Only text content is supported in messages (images and other content are out of scope for v1 and
fail the key extraction with a clear message).

### Keys

Default key extractor `conversation`: a canonical string of the whole input (every message's role,
text, tool calls and tool results, plus the tool names), after replacing UUIDs and ISO timestamps
with placeholders — platform's agent-simulation normalisation, widened so ISO timestamps with
fractional seconds and zone offsets are replaced too. Exact multi-turn replay;
the same last message with a different history does not pick up another conversation's answer.

Alternative `last-user-message` (property `casehub.langchain4j.simulation.key = last-user-message`):
the normalised text of the last USER message only, for hand-written corpora that should not spell
out the history.

Records seeded from YAML without an explicit `key` get their key computed from `input` with the
active extractor at load time; an explicit `key` is kept as written. Platform's corpus lookup matches
on the stored key only (`InMemorySimulationCorpus.lookupByKey`), so this module computes keys for
every corpus it seeds: the base corpus and each profile it pushes (see `ChatSimulation` below). The
extractor is also registered on the runtime (`registerExtractor("chat-model.chat", …)`) so lookups
use it.

**One canonical form.** Platform hands strategies and corpora raw `Map`s (YAML) while calls produce
typed records, so the module converts both ways and computes the key from one canonical map form:
roles upper-case (`SYSTEM`, `USER`, `AI`, `TOOL`), tool-call `arguments` always a JSON string, absent
fields omitted. A typed input and its YAML form give the same key; captured files are written in the
canonical form and must round-trip exactly (a test pins it). *(builder-check call)*

### Replay

- `SimulatedChatModel implements ChatModel`: builds `ChatSimulationInput` from the `ChatRequest`,
  asks `SimulationRuntime.strategyFor("chat-model.chat")`, maps `ChatSimulationOutput` to a
  `ChatResponse` (`AiMessage` with text and/or `ToolExecutionRequest`s, finish reason, token usage).
  The configured strategy comes from the YAML (`strategy: key | seq | nearest | replay | rand`).
- `SimulatedStreamingChatModel implements StreamingChatModel`: the same resolution; emits the whole
  text as one partial response, then the complete response.
- No match → `ChatSimulationMissException` (this module's, `RuntimeException`) naming the method, the
  computed key and the extractor. The model translates platform's `SimulationKeyNotFoundException` and
  `SimulationNoMatchException`, and throws it itself when no strategy is configured for
  `chat-model.chat`. *(builder-check call)*
- Strategies: `key` is the default and the only one that matches on the conversation. `seq`,
  `replay` and `rand` are allowed for scripted or load tests but ignore the request (`replay` returns
  the next recorded answer, whatever was asked); the guide says so. Replay still never calls a real
  model.
- `ChatModelListener`s still fire on the simulated model, so audit and the other modules behave in
  tests as in production.

### Capture

- A `ChatModelListener` (`CapturingChatModelListener`) records each successful exchange: it maps
  `ChatModelResponseContext.chatRequest()` / `.chatResponse()` to input/output, computes the key with
  the active extractor and appends the record to the capture file. Both frameworks attach
  `ChatModelListener` beans to the models they build, so capture covers named and default models,
  streaming included, with no model replacement.
- File: `casehub.langchain4j.simulation.capture-file` (required in capture mode; startup fails
  without it). Format: platform's corpus-file format —

  ```yaml
  chat-model.chat:
    - key: "..."
      input: { ... }
      output: { ... }
  ```

  — so a `simulation.yaml` can list it under `corpus-files` and replay it unchanged.
- Appends are serialised (one writer, synchronised) and flushed per record, so a crashed or killed
  dev run keeps what it captured. An existing file is appended to, not truncated.
- Duplicates (same key) are written once per run; a key already in the file from an earlier run is
  not written again.
- Errors (exchange the listener cannot map, I/O failure) are logged at WARN and never fail the call.

### Configuration of replay

- `casehub.langchain4j.simulation.config` — path to a platform `simulation.yaml`
  (`classpath:` or a file path; this module also accepts and strips `file:` for its own two path
  properties — `corpus-files` inside the YAML follow platform's resolver: plain path or
  `classpath:`). Loaded with `YamlSimulationConfig`, the corpus keyed and seeded into an
  `InMemorySimulationCorpus`, a `SimulationRuntime` built from both. Required in replay mode.
- Exposed as a bean of this module's own type `ChatSimulation` (not `SimulationRuntime`, so it never
  clashes with a runtime bean platform's modules may produce). It offers `pushProfile(name)` (resolves
  the profile, keys its corpus, pushes it as an overlay), `pushOverlay(config, corpus)` (keys the
  corpus first), `popOverlay` / `popAll`, and `runtime()` for anything else. Overlays pushed on the
  raw runtime must carry explicit keys (documented).

### Plain Java

```java
ChatModel model = SimulatedChatModel.builder()
        .config("classpath:test-simulation.yaml")   // or .runtime(simulationRuntime)
        .keyExtractor(ChatKeys.conversation())       // default
        .build();
```

Plus `CapturingChatModelListener.toFile(path)` for capture without a framework.

### Framework wiring

**Quarkus** (`simulation`):

- replay: an `@Alternative @Priority` producer of `ChatModel` and of `StreamingChatModel` returning
  the simulated models, active only when the mode is `replay` (bean is vetoed / producer returns the
  application's model otherwise — builder's choice of mechanism, but `off` must leave the default
  resolution untouched). quarkus-langchain4j AI services use the default `ChatModel`; models selected
  by `@ModelName` are not replaced (documented limit).
- capture: the listener bean, produced only in capture mode.
- The `ChatSimulation` bean, built from `casehub.langchain4j.simulation.config`.

**Spring Boot** (`simulation-spring`):

- replay: a `BeanPostProcessor` replacing every `ChatModel` and `StreamingChatModel` bean with the
  simulated one (the same runtime, extractor and strategy for all) — consistent with how tracking
  wraps beans in Spring.
- capture: the listener bean.
- The `ChatSimulation` bean. Platform's YAML loading uses Jackson 2 (`com.fasterxml`); Spring Boot 4
  defaults to Jackson 3 (`tools.jackson`). The two live in different packages and coexist; shipping
  Jackson 2 through the platform dependency is accepted. *(builder-check call)*
- Everything `@ConditionalOnProperty` on the mode.

### Deliverables beyond code

- Consumer guide section (modes, corpus format, keys, capture → replay workflow, limits).
- An offline example in `examples` with its test (capture a fake model's traffic to a temp file, then
  replay it).
- ARC42STORIES C32 entry updated; BOM entries; module README with "Why this module exists" (D8).

## Left to the builder

- Package and class names beyond those named here; YAML (de)serialisation mechanics (Jackson via
  platform's `yaml-jackson` is fine).
- How the Quarkus producers stay inert when the mode is not `replay` (build-time `@IfBuildProperty`
  vs runtime lookup), as long as `off` changes nothing.
- The exact canonical key string format, as long as it is stable across runs and documented.
- Test structure, following the repo's existing modules (core unit tests, `@QuarkusTest` in the
  Quarkus module, Spring context tests).

## Known limits (to document)

- Hand-built models without listeners are not captured; `@ModelName` models are not replaced in
  Quarkus replay.
- Text-only messages; multimodal content is rejected.
- Streaming replay emits one partial, not the original token chunking.
