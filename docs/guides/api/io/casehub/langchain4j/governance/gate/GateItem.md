# io.casehub.langchain4j.governance.gate.GateItem

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `record`

What the approval port reads from a casehub-work WorkItem.

## Fields

### `callerRef` (`java.lang.String`)

### `candidateGroups` (`java.lang.String`)

### `createdAt` (`java.time.Instant`)

### `createdBy` (`java.lang.String`)

### `id` (`java.util.UUID`)

### `labels` (`java.util.Set<java.lang.String>`)

### `status` (`WorkItemStatus`)

## Record Components

### `callerRef` (`java.lang.String`)

### `candidateGroups` (`java.lang.String`)

the raw comma-separated candidate groups

### `createdAt` (`java.time.Instant`)

### `createdBy` (`java.lang.String`)

### `id` (`java.util.UUID`)

### `labels` (`java.util.Set<java.lang.String>`)

label paths

### `status` (`WorkItemStatus`)

null when the status is not known to this client — treated as still waiting

## Constructors

### `public GateItem(java.util.UUID id, WorkItemStatus status, java.lang.String createdBy, java.lang.String callerRef, java.time.Instant createdAt, java.util.Set<java.lang.String> labels, java.lang.String candidateGroups)`

#### Parameters

- `id` (`java.util.UUID`)
- `status` (`WorkItemStatus`)
- `createdBy` (`java.lang.String`)
- `callerRef` (`java.lang.String`)
- `createdAt` (`java.time.Instant`)
- `labels` (`java.util.Set<java.lang.String>`)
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

### `public java.util.Set<java.lang.String> labels()`

### `public WorkItemStatus status()`

### `public final java.lang.String toString()`
