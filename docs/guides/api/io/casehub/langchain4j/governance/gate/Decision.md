# io.casehub.langchain4j.governance.gate.GatedToolExecutor.Decision

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `record`

What the gate decided; `null` refusal means run the tool.

## Fields

### `auditDecision` (`java.lang.String`)

### `reason` (`java.lang.String`)

### `refusal` (`java.lang.String`)

### `requestId` (`java.util.UUID`)

## Record Components

### `auditDecision` (`java.lang.String`)

### `reason` (`java.lang.String`)

### `refusal` (`java.lang.String`)

### `requestId` (`java.util.UUID`)

## Constructors

### `private Decision(java.lang.String refusal, java.lang.String auditDecision, java.util.UUID requestId, java.lang.String reason)`

#### Parameters

- `refusal` (`java.lang.String`)
- `auditDecision` (`java.lang.String`)
- `requestId` (`java.util.UUID`)
- `reason` (`java.lang.String`)

## Methods

### `public java.lang.String auditDecision()`

### `public final boolean equals(java.lang.Object o)`

#### Parameters

- `o` (`java.lang.Object`)

### `public final int hashCode()`

### `public java.lang.String reason()`

### `public java.lang.String refusal()`

### `static io.casehub.langchain4j.governance.gate.GatedToolExecutor.Decision refuse(java.lang.String refusal, java.lang.String auditDecision, java.util.UUID requestId, java.lang.String reason)`

#### Parameters

- `refusal` (`java.lang.String`)
- `auditDecision` (`java.lang.String`)
- `requestId` (`java.util.UUID`)
- `reason` (`java.lang.String`)

### `public java.util.UUID requestId()`

### `static io.casehub.langchain4j.governance.gate.GatedToolExecutor.Decision run()`

### `static io.casehub.langchain4j.governance.gate.GatedToolExecutor.Decision runApproved(java.util.UUID requestId, java.lang.String reason)`

#### Parameters

- `requestId` (`java.util.UUID`)
- `reason` (`java.lang.String`)

### `public final java.lang.String toString()`
