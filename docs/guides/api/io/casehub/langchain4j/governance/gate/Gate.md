# io.casehub.langchain4j.governance.gate.RiskVerdict.Gate

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `record`

The call needs a human's approval.

## Fields

### `candidateGroups` (`java.util.Set<java.lang.String>`)

### `expiresIn` (`java.time.Duration`)

### `reason` (`java.lang.String`)

### `reversible` (`boolean`)

### `scope` (`java.lang.String`)

## Record Components

### `candidateGroups` (`java.util.Set<java.lang.String>`)

who may approve; never empty

### `expiresIn` (`java.time.Duration`)

how long the request stays open, or `null` for no expiry

### `reason` (`java.lang.String`)

shown to the approver and in the refusal

### `reversible` (`boolean`)

presentational: whether the action can be undone

### `scope` (`java.lang.String`)

the classifier's scope key, or `null`

## Constructors

### `public Gate(java.lang.String reason, boolean reversible, java.util.Set<java.lang.String> candidateGroups, java.time.Duration expiresIn, java.lang.String scope)`

#### Parameters

- `reason` (`java.lang.String`)
- `reversible` (`boolean`)
- `candidateGroups` (`java.util.Set<java.lang.String>`)
- `expiresIn` (`java.time.Duration`)
- `scope` (`java.lang.String`)

## Methods

### `public java.util.Set<java.lang.String> candidateGroups()`

### `public final boolean equals(java.lang.Object o)`

#### Parameters

- `o` (`java.lang.Object`)

### `public java.time.Duration expiresIn()`

### `public final int hashCode()`

### `public java.lang.String reason()`

### `public boolean reversible()`

### `public java.lang.String scope()`

### `public final java.lang.String toString()`
