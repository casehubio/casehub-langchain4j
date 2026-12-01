# Agent Simulation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A `ChatModel` / `StreamingChatModel` that answers LangChain4j requests from a platform simulation corpus (replay), and a `ChatModelListener` that records real traffic into that corpus format (capture), wired for Quarkus, Spring Boot and plain Java.

**Architecture:** `simulation-core` maps LangChain4j requests/responses to one canonical map form, computes keys, builds and keys a platform `SimulationRuntime` (`ChatSimulation`), and provides the simulated models and the capturing listener. `simulation` (Quarkus) and `simulation-spring` activate replay or capture only when `casehub.langchain4j.simulation.mode` says so.

**Tech Stack:** Java 21, LangChain4j 1.19.0, Quarkus 3.39.3, Spring Boot 4.1.1, casehub-platform `simulation-api` / `simulation-core` / `simulation-config-core` 0.4-SNAPSHOT, Jackson 2 YAML (via platform).

**Spec:** `docs/superpowers/specs/2026-12-01-agent-simulation-design.md`

## Global Constraints

- Corpus method qualified name: `chat-model.chat`.
- Mode property `casehub.langchain4j.simulation.mode` = `off` (default) | `replay` | `capture`; `off` registers and wraps nothing.
- Replay config property `casehub.langchain4j.simulation.config` (required in replay); capture file property `casehub.langchain4j.simulation.capture-file` (required in capture); key property `casehub.langchain4j.simulation.key` = `conversation` (default) | `last-user-message`.
- Both path properties accept `classpath:`, `file:` (stripped) and plain paths.
- Replay never calls a real model; a miss throws `ChatSimulationMissException` naming method, key and extractor.
- Canonical form: roles `SYSTEM` `USER` `AI` `TOOL`; tool-call `arguments` always a JSON string; absent fields omitted.
- Key normalisation replaces UUIDs with `<UUID>` and ISO-8601 timestamps (optional fractional seconds, optional `Z`/offset) with `<TIMESTAMP>`.
- Three modules `simulation-core`, `simulation`, `simulation-spring`, artifact IDs `casehub-langchain4j-simulation-core|simulation|simulation-spring`, package root `io.casehub.langchain4j.simulation`; all three in the BOM.
- Capture errors log WARN and never fail the call. Text-only messages; other content rejected with `IllegalArgumentException` naming the content type.
- Commits reference the issue: `Refs #41` (last commit `Closes #41`), end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Never stage local tool files (`.claude/`, `.quill/`, `.mcp.json`, `.mvn/`, `AGENTS.md`, `.superpowers/`); stage by explicit path.

## Review Focus

1. Capturing into a file that already holds records from an earlier run → new records join the same `chat-model.chat` list, earlier ones survive, already-present keys are not duplicated (Task 5 test `captureTwice_sameFile_bothRunsReplay`).
2. A hand-written corpus whose tool-call `arguments` is a YAML map, not a string → same key as the captured string form (Task 2 test `argumentsAsMap_sameKeyAsString`).
3. Parallel requests captured at once → the file stays valid YAML holding every record (Task 5 test `concurrentCaptures_fileStaysValid`).
4. A request with non-text content (image) → `IllegalArgumentException` naming the content type, not an NPE (Task 1 test `imageContent_rejectedWithContentType`).
5. Replay mode without `casehub.langchain4j.simulation.config` → startup fails naming the property, in both frameworks (Task 6 `replayWithoutConfig_failsStartup`, Task 7 `replayWithoutConfig_failsContext`).

---

### Task 1: Module skeleton and canonical codec

**Files:**
- Create: `simulation-core/pom.xml`; `simulation-core/src/main/java/io/casehub/langchain4j/simulation/ChatSimulationInput.java`, `ChatSimulationOutput.java`, `ChatSimulationCodec.java`
- Modify: `pom.xml` (module `simulation-core`; dependencyManagement for `casehub-platform-simulation-api`, `-simulation-core`, `-simulation-config-core` at `${version.io.casehub}`), `bom/pom.xml`
- Test: `simulation-core/src/test/java/io/casehub/langchain4j/simulation/ChatSimulationCodecTest.java`

**Interfaces:**
- Produces:
  - `record ChatSimulationInput(List<Message> messages, List<String> tools)` with nested `record Message(String role, String text, List<ToolCall> toolCalls, String toolCallId, String toolName)` and `record ToolCall(String id, String name, String arguments)` (nullable fields for absent values).
  - `record ChatSimulationOutput(String text, List<ChatSimulationInput.ToolCall> toolCalls, String finishReason, Integer inputTokens, Integer outputTokens)`.
  - `final class ChatSimulationCodec` (static): `ChatSimulationInput input(ChatRequest)`, `ChatSimulationOutput output(ChatResponse)`, `ChatResponse response(ChatSimulationOutput)`, `Map<String,Object> toMap(ChatSimulationInput)`, `Map<String,Object> toMap(ChatSimulationOutput)`, `ChatSimulationInput inputFromMap(Map<?,?>)`, `ChatSimulationOutput outputFromMap(Map<?,?>)`. Map keys: `messages`, `role`, `text`, `toolCalls`, `id`, `name`, `arguments`, `toolCallId`, `toolName`, `tools`; output `text`, `toolCalls`, `finishReason`, `tokenUsage` → `{input, output}`.

- [ ] **Step 1: Write the failing tests** — `ChatSimulationCodecTest`:
  - `request_mapsAllMessageKinds`: a `ChatRequest` with `SystemMessage("sys")`, `UserMessage("hi")`, `AiMessage` with one `ToolExecutionRequest(id "call-1", name "getBalance", arguments "{\"account\":\"acc-100\"}")`, `ToolExecutionResultMessage("call-1","getBalance","3245.00")` and tool specs `getBalance`, `transfer` → input messages roles `SYSTEM, USER, AI, TOOL` in order, AI tool call fields equal, TOOL `toolCallId`/`toolName`/`text` equal, `tools == [getBalance, transfer]`.
  - `inputMap_roundTrips`: `inputFromMap(toMap(input))` equals `input`; `toMap` omits null fields (no `toolCalls` key on a USER message).
  - `output_roundTripsThroughResponse`: `output(response(out))` equals `out` for `text "x"`, one tool call, `finishReason "STOP"`, tokens 42/12; and for text-only output with no usage.
  - `roleCase_normalised`: `inputFromMap` with role `"user"` yields `"USER"`.
  - `imageContent_rejectedWithContentType` (Review Focus 4): `UserMessage` with `ImageContent` → `IllegalArgumentException` whose message contains `"IMAGE"`.

- [ ] **Step 2: Run** `mvn -q test -pl simulation-core -am` — Expected: compilation failure (classes missing).

- [ ] **Step 3: Implement** the records and `ChatSimulationCodec`; `simulation-core/pom.xml` depends on `langchain4j-core` and the three platform simulation artifacts. Finish reasons map by `FinishReason.name()`; unknown names fall back to `OTHER`.

- [ ] **Step 4: Run** `mvn -q test -pl simulation-core -am` — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#41): simulation-core codec between LangChain4j and the corpus form` (pom.xml, bom/pom.xml, simulation-core/**).

### Task 2: Keys

**Files:**
- Create: `simulation-core/src/main/java/io/casehub/langchain4j/simulation/ChatKeys.java`
- Test: `simulation-core/src/test/java/io/casehub/langchain4j/simulation/ChatKeysTest.java`

**Interfaces:**
- Consumes: `ChatSimulationInput`, `ChatSimulationCodec.inputFromMap`.
- Produces: `final class ChatKeys`: `static KeyExtractor<Object> conversation()`, `static KeyExtractor<Object> lastUserMessage()`, `static KeyExtractor<Object> named(String name)` (`"conversation"` | `"last-user-message"`, else `IllegalArgumentException` listing both), `static String normalise(String)`. Extractors accept a `ChatSimulationInput` or a `Map` (converted with `inputFromMap`); each extractor's `toString()` is its name.

- [ ] **Step 1: Write the failing tests** — `ChatKeysTest`:
  - `typedAndMap_sameKey`: `conversation().extract(input) == conversation().extract(toMap(input))`.
  - `argumentsAsMap_sameKeyAsString` (Review Focus 2): a map input whose tool-call `arguments` is `Map.of("account","acc-100")` gives the same key as `arguments` `"{\"account\":\"acc-100\"}"`.
  - `differentHistory_differentKey`: same last user text, different earlier messages → different `conversation()` keys, equal `lastUserMessage()` keys.
  - `uuidAndTimestamps_normalised`: texts differing only in a UUID, in `2026-12-01T10:15:30Z`, `2026-12-01T10:15:30.123+02:00` → equal keys.
  - `named_rejectsUnknown`: `named("x")` throws with both valid names in the message.
  - `lastUserMessage_noUserMessage`: throws `IllegalArgumentException`.

- [ ] **Step 2: Run** `mvn -q test -pl simulation-core -Dtest=ChatKeysTest` — Expected: FAIL (class missing).

- [ ] **Step 3: Implement** `ChatKeys`: canonical string = normalised `toMap` form serialised deterministically (sorted keys, arguments parsed and re-serialised compactly so map and string forms agree). Exact format is the builder's call; document it in the class Javadoc.

- [ ] **Step 4: Run** the same command — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#41): conversation and last-user-message keys`.

### Task 3: ChatSimulation — keyed runtime, profiles, overlays

**Files:**
- Create: `simulation-core/src/main/java/io/casehub/langchain4j/simulation/ChatSimulation.java`, `SimulationPaths.java`
- Test: `simulation-core/src/test/java/io/casehub/langchain4j/simulation/ChatSimulationTest.java`, `simulation-core/src/test/resources/simulation/test-simulation.yaml`, `simulation-core/src/test/resources/simulation/test-corpus.yaml`

**Interfaces:**
- Consumes: `ChatKeys`, `ChatSimulationCodec`.
- Produces:
  - `final class SimulationPaths`: `static InputStream open(String location)` — `classpath:` from the context class loader, `file:` stripped, else a file path; missing → `IllegalArgumentException` naming the location.
  - `final class ChatSimulation`: `static final String METHOD = "chat-model.chat"`; `static ChatSimulation load(String configLocation, KeyExtractor<Object> keys)`; `static ChatSimulation of(SimulationRuntime runtime, KeyExtractor<Object> keys)` (caller-built runtime; records must carry keys); `SimulationRuntime runtime()`; `KeyExtractor<Object> keys()`; `SimulationOverlay pushProfile(String name)` (unknown → `IllegalArgumentException`); `SimulationOverlay pushOverlay(SimulationConfig, SimulationCorpus<Object,Object>)`; `void popOverlay(SimulationOverlay)`; `void popAll()`.
  - Loading: `YamlSimulationConfig` from `SimulationPaths.open`, `loadAllCorpus()` → for `METHOD`, records with a null key are re-created with `keys.extract(input)`; seeded into a new `InMemorySimulationCorpus`; `new SimulationRuntime(config, corpus)`; `runtime.registerExtractor(METHOD, keys)`. Profiles: `config.resolve(name)` → re-key the profile corpus the same way → `runtime.pushOverlay(profile.config(), keyedCorpus)`.

- [ ] **Step 1: Write the failing tests** — `ChatSimulationTest` (fixtures: `test-simulation.yaml` with `methods: chat-model.chat: strategy: key`, two inline records without keys, `corpus-files: [classpath:simulation/test-corpus.yaml]` holding one keyed record; profile `alt` overriding one answer):
  - `load_keysRecordsWithoutKey`: `runtime().strategyFor(METHOD)` resolves the first inline record's typed input to its output.
  - `load_keepsExplicitKey`: the corpus-file record is found by its explicit key.
  - `pushProfile_overridesAnswer_popRestores`.
  - `load_fileAndPlainPaths`: the same YAML copied to a temp file loads via `"file:" + path` and via `path`.
  - `load_missingLocation_namesIt`.

- [ ] **Step 2: Run** `mvn -q test -pl simulation-core -Dtest=ChatSimulationTest` — Expected: FAIL.

- [ ] **Step 3: Implement** `SimulationPaths` and `ChatSimulation` as specified.

- [ ] **Step 4: Run** — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#41): ChatSimulation — keyed platform runtime with profiles and overlays`.

### Task 4: Simulated models

**Files:**
- Create: `simulation-core/src/main/java/io/casehub/langchain4j/simulation/SimulatedChatModel.java`, `SimulatedStreamingChatModel.java`, `ChatSimulationMissException.java`
- Test: `simulation-core/src/test/java/io/casehub/langchain4j/simulation/SimulatedChatModelTest.java`

**Interfaces:**
- Consumes: `ChatSimulation`, `ChatSimulationCodec`.
- Produces:
  - `class ChatSimulationMissException extends RuntimeException` — `(String method, String key, String extractor, Throwable cause)`, getters `method()`, `key()`, `extractor()`; message contains all three.
  - `class SimulatedChatModel implements ChatModel` — `doChat(ChatRequest)`, `listeners()`; `static Builder builder()` with `config(String)`, `simulation(ChatSimulation)`, `keyExtractor(KeyExtractor<Object>)` (default `ChatKeys.conversation()`), `listeners(List<ChatModelListener>)`, `build()` (neither config nor simulation → `IllegalStateException`). Resolution: `simulation.runtime().strategyFor(METHOD)`; empty → miss; `SimulationKeyNotFoundException` / `SimulationNoMatchException` → miss with cause; result is a `Map` (→ `outputFromMap`) or a `ChatSimulationOutput`.
  - `class SimulatedStreamingChatModel implements StreamingChatModel` — same builder shape; `doChat(ChatRequest, StreamingChatResponseHandler)`: on success `onPartialResponse(text)` once when text is non-empty, then `onCompleteResponse(response)`; on miss `onError(ChatSimulationMissException)`.

- [ ] **Step 1: Write the failing tests** — `SimulatedChatModelTest` (reuse Task 3 fixtures):
  - `chat_answersFromCorpus`: `model.chat(request)` text equals the corpus output.
  - `chat_toolCallOutput`: a record whose output has a tool call → `aiMessage().toolExecutionRequests()` with that name and arguments.
  - `chat_miss_namesKeyAndExtractor`: unknown question → `ChatSimulationMissException` with `method() == "chat-model.chat"`, non-blank `key()`, `extractor() == "conversation"`.
  - `chat_noStrategyConfigured_isMiss`: YAML without `chat-model.chat` → miss.
  - `chat_firesListeners`: a recording `ChatModelListener` passed to the builder sees one `onRequest` and one `onResponse`.
  - `streaming_emitsPartialThenComplete` and `streaming_miss_callsOnError`.
  - `builder_requiresConfigOrSimulation`.

- [ ] **Step 2: Run** `mvn -q test -pl simulation-core -Dtest=SimulatedChatModelTest` — Expected: FAIL.

- [ ] **Step 3: Implement** the three classes.

- [ ] **Step 4: Run** — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#41): SimulatedChatModel and SimulatedStreamingChatModel`.

### Task 5: Capture

**Files:**
- Create: `simulation-core/src/main/java/io/casehub/langchain4j/simulation/CorpusFileWriter.java`, `CapturingChatModelListener.java`
- Test: `simulation-core/src/test/java/io/casehub/langchain4j/simulation/CaptureTest.java`

**Interfaces:**
- Consumes: `ChatSimulationCodec`, `ChatKeys`, `SimulatedChatModel` (for the replay round trip).
- Produces:
  - `final class CorpusFileWriter` — `CorpusFileWriter(Path file)`; `synchronized boolean append(String key, Map<String,Object> input, Map<String,Object> output)` (false when the key is already in the file); on construction reads existing `chat-model.chat` records (missing file → empty; unreadable file → `IllegalStateException` naming the path). Each append rewrites the whole file (temp file in the same directory + atomic move), so the file is always complete YAML in platform's corpus-file format: `chat-model.chat: [ {key, input, output}, … ]`.
  - `class CapturingChatModelListener implements ChatModelListener` — `static CapturingChatModelListener toFile(String location, KeyExtractor<Object> keys)` (location via the `file:`-stripping rule; `classpath:` rejected); `onResponse(ChatModelResponseContext)` maps request/response, computes the key, appends; any exception → WARN, swallowed.

- [ ] **Step 1: Write the failing tests** — `CaptureTest` (temp dir):
  - `captureThenReplay_sameAnswer`: a fake `ChatModel` (fixed `AiMessage("captured")`) with the listener attached; one `chat`; then a `simulation.yaml` with `strategy: key` and `corpus-files: [<captured file>]` → `SimulatedChatModel` returns `"captured"` for the same request.
  - `captureTwice_sameFile_bothRunsReplay` (Review Focus 1): two listeners created in turn on the same file, different questions, plus a repeat of the first → file has exactly 2 records; both replay.
  - `concurrentCaptures_fileStaysValid` (Review Focus 3): 16 threads × distinct questions → file parses, 16 records.
  - `captureFailure_doesNotFailCall`: listener on a path inside a non-writable directory → `chat` still returns the model's answer.
  - `toFile_rejectsClasspath`.

- [ ] **Step 2: Run** `mvn -q test -pl simulation-core -Dtest=CaptureTest` — Expected: FAIL.

- [ ] **Step 3: Implement** both classes (YAML via platform's Jackson 2 YAML mapper).

- [ ] **Step 4: Run** `mvn -q test -pl simulation-core` — Expected: all simulation-core tests PASS.

- [ ] **Step 5: Commit** `feat(#41): capture exchanges into a replayable corpus file`.

### Task 6: Quarkus wiring

**Files:**
- Create: `simulation/pom.xml`; `simulation/src/main/java/io/casehub/langchain4j/simulation/quarkus/SimulationBeans.java`; tests under `simulation/src/test/java/io/casehub/langchain4j/simulation/quarkus/` and `simulation/src/test/resources/`
- Modify: `pom.xml` (module), `bom/pom.xml`

**Interfaces:**
- Consumes: Tasks 2–5.
- Produces: `SimulationBeans` (`@ApplicationScoped`), `static final int PRIORITY = 500`:
  - replay — producers guarded by `@IfBuildProperty(name = "casehub.langchain4j.simulation.mode", stringValue = "replay")` (the mode is a build-time property in Quarkus; document it): `@Produces @ApplicationScoped ChatSimulation` (from `casehub.langchain4j.simulation.config`, missing → `IllegalStateException` naming the property; created eagerly at `StartupEvent`), and `@Produces @Alternative @Priority(PRIORITY) @ApplicationScoped` `ChatModel` / `StreamingChatModel` returning the simulated models with all `ChatModelListener` beans (`@Any Instance<ChatModelListener>`).
  - capture — `@IfBuildProperty(... stringValue = "capture")`: `@Produces @ApplicationScoped CapturingChatModelListener` from `casehub.langchain4j.simulation.capture-file` (missing → `IllegalStateException` naming it).
  - key extractor from `casehub.langchain4j.simulation.key` via `ChatKeys.named`.

- [ ] **Step 1: Write the failing tests** (`@QuarkusTest` + `QuarkusTestProfile` config overrides; an app `ChatModel` producer in test sources that throws if called):
  - `ReplayModeTest.defaultChatModel_isSimulated`: injected `ChatModel` answers from a test corpus; the throwing app model is never called.
  - `ReplayModeTest.simulationBean_pushProfile`: injected `ChatSimulation.pushProfile("alt")` changes the answer.
  - `CaptureModeTest.listenerWritesFile`: calling the app `ChatModel` (a non-throwing fake built with the injected listener in `listeners()`) writes the capture file.
  - `OffModeTest.appModelUntouched`: no mode → injected `ChatModel` is the app's.
  - `ReplayWithoutConfigTest.replayWithoutConfig_failsStartup` (Review Focus 5): use `QuarkusUnitTest`/`@QuarkusTest` startup failure assertion pattern available in the repo, or a unit test of the producer method — assert the message names `casehub.langchain4j.simulation.config`.

- [ ] **Step 2: Run** `mvn -q test -pl simulation -am` — Expected: FAIL.

- [ ] **Step 3: Implement** `SimulationBeans` and the pom (deps: `simulation-core`, `quarkus-arc`; test: `quarkus-junit`).

- [ ] **Step 4: Run** — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#41): Quarkus wiring for replay and capture`.

### Task 7: Spring Boot wiring

**Files:**
- Create: `simulation-spring/pom.xml`; `simulation-spring/src/main/java/io/casehub/langchain4j/simulation/spring/SimulationAutoConfiguration.java`; `simulation-spring/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`; tests under `simulation-spring/src/test/java/io/casehub/langchain4j/simulation/spring/`
- Modify: `pom.xml` (module), `bom/pom.xml`

**Interfaces:**
- Consumes: Tasks 2–5.
- Produces: `SimulationAutoConfiguration` (`@AutoConfiguration`, follow `TrackingAutoConfiguration`'s style):
  - replay (`@ConditionalOnProperty(name = "casehub.langchain4j.simulation.mode", havingValue = "replay")`): `ChatSimulation` bean (missing config → `IllegalStateException` naming the property); a static `BeanPostProcessor` replacing each `ChatModel` bean with a `SimulatedChatModel` and each `StreamingChatModel` bean with a `SimulatedStreamingChatModel`, carrying over the replaced bean's `listeners()`; already-simulated beans untouched.
  - capture (`havingValue = "capture"`): `CapturingChatModelListener` bean.
  - key extractor from `casehub.langchain4j.simulation.key` via `ChatKeys.named` (default `conversation`).

- [ ] **Step 1: Write the failing tests** (`ApplicationContextRunner`):
  - `replay_replacesChatModelBeans_keepsListeners`.
  - `replay_replacesStreamingChatModelBeans`.
  - `capture_registersListener` and `off_registersNothing`.
  - `replayWithoutConfig_failsContext` (Review Focus 5): context fails; root cause message names `casehub.langchain4j.simulation.config`.

- [ ] **Step 2: Run** `mvn -q test -pl simulation-spring -am` — Expected: FAIL.

- [ ] **Step 3: Implement** the auto-configuration and pom (deps: `simulation-core`, `spring-boot-autoconfigure`; test: `spring-boot-test`).

- [ ] **Step 4: Run** — Expected: PASS.

- [ ] **Step 5: Commit** `feat(#41): Spring Boot wiring for replay and capture`.

### Task 8: Docs, example, roadmap

**Files:**
- Create: `simulation-core/README.md` (with "## Why this module exists": different category — testing infrastructure, D8), `examples/src/main/java/io/casehub/langchain4j/examples/SimulationExample.java`, `examples/src/test/java/io/casehub/langchain4j/examples/SimulationExampleTest.java`
- Modify: `docs/guides/consumer-guide.md` (new module section: modes, corpus format with the YAML from the spec, keys, capture→replay workflow, strategies note — only `key` matches the conversation, `seq`/`replay`/`rand` ignore the request; Quarkus mode is build-time; known limits from the spec), `examples/pom.xml` (dep `simulation-core`), `ARC42STORIES.MD` (C32 status ✅ with key classes and issue), `CLAUDE.md` is NOT modified.

**Interfaces:**
- Consumes: `CapturingChatModelListener`, `SimulatedChatModel`.

- [ ] **Step 1: Write the failing test** — `SimulationExampleTest.captureThenReplay`: `SimulationExample.captureThenReplay(tempDir)` returns the same answer twice (first from a fake model with the capturing listener, second from the simulated model reading the captured file).

- [ ] **Step 2: Run** `mvn -q test -pl examples -am -Dtest=SimulationExampleTest` — Expected: FAIL.

- [ ] **Step 3: Implement** the example; write the docs.

- [ ] **Step 4: Run** `mvn clean install` at the root — Expected: BUILD SUCCESS, all modules green (BomCoverageTest included).

- [ ] **Step 5: Commit** `docs(#41): agent simulation guide, example and roadmap` with `Closes #41`.
