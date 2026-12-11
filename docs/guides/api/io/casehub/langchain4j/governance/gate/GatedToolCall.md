# io.casehub.langchain4j.governance.gate.GatedToolCall

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `record`

One tool call an agent wants to make, as the gate sees it.

## Fields

### `actionType` (`java.lang.String`)

### `agentName` (`java.lang.String`)

### `arguments` (`java.util.Map<java.lang.String,java.lang.Object>`)

### `tenancyId` (`java.lang.String`)

### `toolName` (`java.lang.String`)

## Record Components

### `actionType` (`java.lang.String`)

the `GatedAction` value, or the tool name

### `agentName` (`java.lang.String`)

the agent making the call

### `arguments` (`java.util.Map<java.lang.String,java.lang.Object>`)

the parsed arguments, by parameter name

### `tenancyId` (`java.lang.String`)

the tenant the call runs for

### `toolName` (`java.lang.String`)

the tool's name as the model called it

## Constructors

### `public GatedToolCall(java.lang.String agentName, java.lang.String toolName, java.lang.String actionType, java.util.Map<java.lang.String,java.lang.Object> arguments, java.lang.String tenancyId)`

#### Parameters

- `agentName` (`java.lang.String`)
- `toolName` (`java.lang.String`)
- `actionType` (`java.lang.String`)
- `arguments` (`java.util.Map<java.lang.String,java.lang.Object>`)
- `tenancyId` (`java.lang.String`)

## Methods

### `public java.lang.String actionType()`

### `public java.lang.String agentName()`

### `public java.util.Map<java.lang.String,java.lang.Object> arguments()`

### `public final boolean equals(java.lang.Object o)`

#### Parameters

- `o` (`java.lang.Object`)

### `public final int hashCode()`

### `public java.lang.String tenancyId()`

### `public final java.lang.String toString()`

### `public java.lang.String toolName()`
