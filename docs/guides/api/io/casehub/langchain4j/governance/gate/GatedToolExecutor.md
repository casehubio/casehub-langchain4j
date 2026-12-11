# io.casehub.langchain4j.governance.gate.GatedToolExecutor

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `class`

Runs one tool only when the gate allows it; see `OversightToolGate`.

## Fields

### `LOG` (`Logger`)

### `actionType` (`java.lang.String`)

### `agentName` (`java.lang.String`)

### `approvals` (`io.casehub.langchain4j.governance.gate.ApprovalPort`)

### `delegate` (`ToolExecutor`)

### `lineage` (`CasehubAgentListener`)

### `locks` (`io.casehub.langchain4j.governance.gate.FingerprintLocks`)

### `risk` (`io.casehub.langchain4j.governance.gate.RiskPort`)

### `tenancyId` (`java.util.function.Supplier<java.lang.String>`)

### `writer` (`AuditEntryWriter`)

## Constructors

### `GatedToolExecutor(ToolExecutor delegate, java.lang.String agentName, java.lang.String actionType, io.casehub.langchain4j.governance.gate.RiskPort risk, io.casehub.langchain4j.governance.gate.ApprovalPort approvals, java.util.function.Supplier<java.lang.String> tenancyId, AuditEntryWriter writer, CasehubAgentListener lineage, io.casehub.langchain4j.governance.gate.FingerprintLocks locks)`

#### Parameters

- `delegate` (`ToolExecutor`)
- `agentName` (`java.lang.String`)
- `actionType` (`java.lang.String`)
- `risk` (`io.casehub.langchain4j.governance.gate.RiskPort`)
- `approvals` (`io.casehub.langchain4j.governance.gate.ApprovalPort`)
- `tenancyId` (`java.util.function.Supplier<java.lang.String>`)
- `writer` (`AuditEntryWriter`)
- `lineage` (`CasehubAgentListener`)
- `locks` (`io.casehub.langchain4j.governance.gate.FingerprintLocks`)

## Methods

### `private void audit(ToolExecutionRequest request, java.util.function.Supplier<java.lang.Object> memoryIdSource, io.casehub.langchain4j.governance.gate.GatedToolExecutor.Decision decision)`

#### Parameters

- `request` (`ToolExecutionRequest`)
- `memoryIdSource` (`java.util.function.Supplier<java.lang.Object>`)
- `decision` (`io.casehub.langchain4j.governance.gate.GatedToolExecutor.Decision`)

### `private io.casehub.langchain4j.governance.gate.GatedToolExecutor.Decision decide(ToolExecutionRequest request)`

#### Parameters

- `request` (`ToolExecutionRequest`)

### `public java.lang.String execute(ToolExecutionRequest request, java.lang.Object memoryId)`

#### Parameters

- `request` (`ToolExecutionRequest`)
- `memoryId` (`java.lang.Object`)

### `public ToolExecutionResult executeWithContext(ToolExecutionRequest request, InvocationContext context)`

#### Parameters

- `request` (`ToolExecutionRequest`)
- `context` (`InvocationContext`)

### `private io.casehub.langchain4j.governance.gate.GatedToolExecutor.Decision gated(io.casehub.langchain4j.governance.gate.GatedToolCall call, io.casehub.langchain4j.governance.gate.RiskVerdict.Gate gate)`

#### Parameters

- `call` (`io.casehub.langchain4j.governance.gate.GatedToolCall`)
- `gate` (`io.casehub.langchain4j.governance.gate.RiskVerdict.Gate`)

### `private static java.lang.Object memoryId(InvocationContext context)`

#### Parameters

- `context` (`InvocationContext`)

### `private static io.casehub.langchain4j.governance.gate.GatedToolExecutor.Decision pending(java.lang.String tool, io.casehub.langchain4j.governance.gate.RiskVerdict.Gate gate, java.util.UUID requestId)`

#### Parameters

- `tool` (`java.lang.String`)
- `gate` (`io.casehub.langchain4j.governance.gate.RiskVerdict.Gate`)
- `requestId` (`java.util.UUID`)

### `private static io.casehub.langchain4j.governance.gate.GatedToolExecutor.Decision unchecked(java.lang.String tool, java.lang.String reason, java.util.UUID requestId)`

#### Parameters

- `tool` (`java.lang.String`)
- `reason` (`java.lang.String`)
- `requestId` (`java.util.UUID`)
