# io.casehub.langchain4j.governance.gate.ApprovalState

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `enum`

Where an approval request stands.

## Enum Constants

### `APPROVED` (`io.casehub.langchain4j.governance.gate.ApprovalState`)

A human approved it.

### `NO_DECISION` (`io.casehub.langchain4j.governance.gate.ApprovalState`)

It ended without a decision (expired, faulted, escalated).

### `REJECTED` (`io.casehub.langchain4j.governance.gate.ApprovalState`)

A human rejected or cancelled it.

### `WAITING` (`io.casehub.langchain4j.governance.gate.ApprovalState`)

Nobody has decided yet.

## Constructors

### `private ApprovalState()`

## Methods

### `public static io.casehub.langchain4j.governance.gate.ApprovalState valueOf(java.lang.String name)`

#### Parameters

- `name` (`java.lang.String`)

### `public static io.casehub.langchain4j.governance.gate.ApprovalState[] values()`
