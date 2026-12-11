# io.casehub.langchain4j.governance.gate.HttpWorkItemGateway.Item

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `record`

## Fields

### `callerRef` (`java.lang.String`)

### `candidateGroups` (`java.lang.String`)

### `createdAt` (`java.time.Instant`)

### `createdBy` (`java.lang.String`)

### `id` (`java.util.UUID`)

### `labels` (`java.util.List<io.casehub.langchain4j.governance.gate.HttpWorkItemGateway.Label>`)

### `status` (`java.lang.String`)

## Record Components

### `callerRef` (`java.lang.String`)

### `candidateGroups` (`java.lang.String`)

### `createdAt` (`java.time.Instant`)

### `createdBy` (`java.lang.String`)

### `id` (`java.util.UUID`)

### `labels` (`java.util.List<io.casehub.langchain4j.governance.gate.HttpWorkItemGateway.Label>`)

### `status` (`java.lang.String`)

## Constructors

### `private Item(java.util.UUID id, java.lang.String status, java.lang.String createdBy, java.lang.String callerRef, java.time.Instant createdAt, java.util.List<io.casehub.langchain4j.governance.gate.HttpWorkItemGateway.Label> labels, java.lang.String candidateGroups)`

#### Parameters

- `id` (`java.util.UUID`)
- `status` (`java.lang.String`)
- `createdBy` (`java.lang.String`)
- `callerRef` (`java.lang.String`)
- `createdAt` (`java.time.Instant`)
- `labels` (`java.util.List<io.casehub.langchain4j.governance.gate.HttpWorkItemGateway.Label>`)
- `candidateGroups` (`java.lang.String`)

## Methods

### `public java.lang.String callerRef()`

### `public java.lang.String candidateGroups()`

### `public java.time.Instant createdAt()`

### `public java.lang.String createdBy()`

### `public final boolean equals(java.lang.Object o)`

#### Parameters

- `o` (`java.lang.Object`)

### `public final int hashCode()`

### `public java.util.UUID id()`

### `public java.util.List<io.casehub.langchain4j.governance.gate.HttpWorkItemGateway.Label> labels()`

### `public java.lang.String status()`

### `private static WorkItemStatus status(java.lang.String value)`

#### Parameters

- `value` (`java.lang.String`)

### `io.casehub.langchain4j.governance.gate.GateItem toGateItem()`

### `public final java.lang.String toString()`
