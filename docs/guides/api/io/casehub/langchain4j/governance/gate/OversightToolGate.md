# io.casehub.langchain4j.governance.gate.OversightToolGate

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `class`

Puts human approval in front of an agent's risky tool calls.

<pre>`AgenticServices.agentBuilder(Treasurer.class)
    .chatModel(model)
    .tools(gate.forAgent("treasurer").wrap(new PaymentTools()))
    .build();`</pre>

<p>Every call of a wrapped tool is classified first. A call that needs approval does not run:
the model receives a result starting with #REFUSAL_PREFIX that names the approval
request. Once a human approves it, the same call (same tool, same arguments) runs exactly once.
When anything needed for the decision is missing or fails, the call is refused — never run.

## Fields

### `REFUSAL_PREFIX` (`java.lang.String`)

Every refused call's result starts with this text.

### `approvals` (`io.casehub.langchain4j.governance.gate.ApprovalPort`)

### `lineage` (`CasehubAgentListener`)

### `locks` (`io.casehub.langchain4j.governance.gate.FingerprintLocks`)

### `risk` (`io.casehub.langchain4j.governance.gate.RiskPort`)

### `tenancyId` (`java.util.function.Supplier<java.lang.String>`)

### `writer` (`AuditEntryWriter`)

## Constructors

### `public OversightToolGate(io.casehub.langchain4j.governance.gate.RiskPort riskOrNull, io.casehub.langchain4j.governance.gate.ApprovalPort approvalsOrNull, java.util.function.Supplier<java.lang.String> tenancyId, AuditEntryWriter writer, CasehubAgentListener lineageOrNull)`

#### Parameters

- `riskOrNull` (`io.casehub.langchain4j.governance.gate.RiskPort`) — how calls are classified; `null` lets every call run
- `approvalsOrNull` (`io.casehub.langchain4j.governance.gate.ApprovalPort`) — where approval requests live; `null` refuses every call that needs one
- `tenancyId` (`java.util.function.Supplier<java.lang.String>`) — supplies the current tenant; a call needing classification is refused without one
- `writer` (`AuditEntryWriter`) — where gate decisions are audited
- `lineageOrNull` (`CasehubAgentListener`) — the agent listener whose lineage gate entries join, or `null`

## Methods

### `public io.casehub.langchain4j.governance.gate.OversightToolGate.ForAgent forAgent(java.lang.String agentName)`

Starts wrapping the tools of one agent; the name identifies the agent to classifiers and approvers.

#### Parameters

- `agentName` (`java.lang.String`)
