# io.casehub.langchain4j.governance.GovernanceAgentListener

**Package:** `io.casehub.langchain4j.governance`

**Kind:** `class`

Adds trust to the causal lineage recorded by `CasehubAgentListener`:

<ul>
  <li>the agent's current trust score is recorded on its STARTED entry, and
  <li>every completed or failed invocation is reported to the trust system as an outcome.
</ul>

<p>It extends the audit listener rather than running beside it, so an application using both
modules gets one lineage, not two.

<p><b>This listener observes; it cannot veto.</b> LangChain4j catches every exception thrown by
an `AgentListener` and runs the agent anyway (see `ListenerAbortContractTest`), so
an approval gate cannot be enforced from here.

<p>A failing `TrustPort` never breaks the agent invocation or the lineage.

## Fields

### `LOG` (`Logger`)

### `tenancyId` (`java.util.function.Supplier<java.lang.String>`)

### `trust` (`io.casehub.langchain4j.governance.TrustPort`)

## Constructors

### `public GovernanceAgentListener(AuditEntryWriter writer, io.casehub.langchain4j.governance.TrustPort trustOrNull, java.util.function.Supplier<java.lang.String> tenancyId)`

#### Parameters

- `writer` (`AuditEntryWriter`)
- `trustOrNull` (`io.casehub.langchain4j.governance.TrustPort`) — the trust system, or `null` to record lineage only
- `tenancyId` (`java.util.function.Supplier<java.lang.String>`) — supplies the current tenant; outcomes are not recorded without one

## Methods

### `public void afterAgentInvocation(AgentResponse response)`

#### Parameters

- `response` (`AgentResponse`)

### `public void onAgentInvocationError(AgentInvocationError error)`

#### Parameters

- `error` (`AgentInvocationError`)

### `private void recordOutcome(java.lang.String agentName, AgenticScope scope, boolean success)`

#### Parameters

- `agentName` (`java.lang.String`)
- `scope` (`AgenticScope`)
- `success` (`boolean`)

### `protected java.util.Map<java.lang.String,java.lang.Object> startData(AgentRequest request)`

#### Parameters

- `request` (`AgentRequest`)

### `protected boolean toolPerformed(AfterAgentToolExecution after)`

A call refused by the `OversightToolGate` did not run, although LangChain4j reports it.

#### Parameters

- `after` (`AfterAgentToolExecution`)
