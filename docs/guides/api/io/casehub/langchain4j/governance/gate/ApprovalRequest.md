# io.casehub.langchain4j.governance.gate.ApprovalRequest

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `record`

One approval request for one tool call.

## Fields

### `approverGroups` (`java.util.Set<java.lang.String>`)

### `createdAt` (`java.time.Instant`)

### `id` (`java.util.UUID`)

### `state` (`io.casehub.langchain4j.governance.gate.ApprovalState`)

### `used` (`boolean`)

## Record Components

### `approverGroups` (`java.util.Set<java.lang.String>`)

the groups the request was routed to; an approval only counts for a rule
    that names the same groups

### `createdAt` (`java.time.Instant`)

### `id` (`java.util.UUID`)

### `state` (`io.casehub.langchain4j.governance.gate.ApprovalState`)

### `used` (`boolean`)

whether an approved request already authorised an execution

## Constructors

### `public ApprovalRequest(java.util.UUID id, io.casehub.langchain4j.governance.gate.ApprovalState state, boolean used, java.time.Instant createdAt, java.util.Set<java.lang.String> approverGroups)`

#### Parameters

- `id` (`java.util.UUID`)
- `state` (`io.casehub.langchain4j.governance.gate.ApprovalState`)
- `used` (`boolean`)
- `createdAt` (`java.time.Instant`)
- `approverGroups` (`java.util.Set<java.lang.String>`)

## Methods

### `public java.util.Set<java.lang.String> approverGroups()`

### `public java.time.Instant createdAt()`

### `public final boolean equals(java.lang.Object o)`

#### Parameters

- `o` (`java.lang.Object`)

### `public final int hashCode()`

### `public java.util.UUID id()`

### `public io.casehub.langchain4j.governance.gate.ApprovalState state()`

### `public final java.lang.String toString()`

### `public boolean used()`
