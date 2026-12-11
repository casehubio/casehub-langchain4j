# io.casehub.langchain4j.governance.gate.WorkItemApprovalPort

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `class`

`ApprovalPort` backed by casehub-work WorkItems. Each request carries the label
#LABEL_PREFIX`<fingerprint>`; an approved request that authorised its execution
also carries #USED_LABEL.

<p>Status meaning follows engine's own action gate: `COMPLETED` is approved;
`REJECTED`, `CANCELLED`, `OBSOLETE` are rejected; `EXPIRED`,
`FAULTED`, `ESCALATED` ended without a decision; anything else is still waiting.

## Fields

### `APPLIED_BY` (`java.lang.String`)

### `CALLER_REF_PREFIX` (`java.lang.String`)

### `LABEL_PREFIX` (`java.lang.String`)

### `MAPPER` (`ObjectMapper`)

### `USED_LABEL` (`java.lang.String`)

### `gateway` (`io.casehub.langchain4j.governance.gate.WorkItemGateway`)

## Constructors

### `public WorkItemApprovalPort(WorkItemApi api)`

In-process: over the casehub-work `WorkItemApi` bean.

#### Parameters

- `api` (`WorkItemApi`)

## Methods

### `public io.casehub.langchain4j.governance.gate.ApprovalRequest create(io.casehub.langchain4j.governance.gate.GatedToolCall call, java.lang.String fingerprint, io.casehub.langchain4j.governance.gate.RiskVerdict.Gate gate)`

#### Parameters

- `call` (`io.casehub.langchain4j.governance.gate.GatedToolCall`)
- `fingerprint` (`java.lang.String`)
- `gate` (`io.casehub.langchain4j.governance.gate.RiskVerdict.Gate`)

### `public java.util.Optional<io.casehub.langchain4j.governance.gate.ApprovalRequest> latest(java.lang.String tenancyId, java.lang.String fingerprint)`

Reads every matching request (the store returns label matches in no particular order) and keeps only
requests this gate created for this exact call: matching `callerRef` and an
`agent:` creator. A label alone is not trusted — labels can be added by anyone who can
edit a WorkItem.

#### Parameters

- `tenancyId` (`java.lang.String`)
- `fingerprint` (`java.lang.String`)

### `public void markUsed(io.casehub.langchain4j.governance.gate.ApprovalRequest request, java.lang.String tenancyId)`

#### Parameters

- `request` (`io.casehub.langchain4j.governance.gate.ApprovalRequest`)
- `tenancyId` (`java.lang.String`)

### `private static java.lang.String payload(io.casehub.langchain4j.governance.gate.GatedToolCall call, io.casehub.langchain4j.governance.gate.RiskVerdict.Gate gate)`

#### Parameters

- `call` (`io.casehub.langchain4j.governance.gate.GatedToolCall`)
- `gate` (`io.casehub.langchain4j.governance.gate.RiskVerdict.Gate`)

### `static io.casehub.langchain4j.governance.gate.ApprovalState state(WorkItemStatus status)`

#### Parameters

- `status` (`WorkItemStatus`)

### `private static io.casehub.langchain4j.governance.gate.ApprovalRequest toRequest(io.casehub.langchain4j.governance.gate.GateItem item)`

#### Parameters

- `item` (`io.casehub.langchain4j.governance.gate.GateItem`)
