# io.casehub.langchain4j.governance.gate.OversightToolGate.ForAgent

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `class`

Wraps tools for one agent.

## Fields

### `agentName` (`java.lang.String`)

## Constructors

### `private ForAgent(java.lang.String agentName)`

#### Parameters

- `agentName` (`java.lang.String`)

## Methods

### `private ToolExecutor executor(ToolExecutor delegate, java.lang.String actionType)`

#### Parameters

- `delegate` (`ToolExecutor`)
- `actionType` (`java.lang.String`)

### `public java.util.Map<ToolSpecification,ToolExecutor> wrap(java.lang.Object[] toolObjects)`

Wraps every public `@Tool` method of the given objects, as LangChain4j would register
them.

#### Parameters

- `toolObjects` (`java.lang.Object[]`)

#### Throws

- `IllegalArgumentException` — when an object has no public `@Tool` method (for
    example a framework proxy — pass the target object) or two tools share a name

### `public java.util.Map<ToolSpecification,ToolExecutor> wrap(java.util.Map<ToolSpecification,ToolExecutor> tools)`

Wraps existing executors; the tool name is the action type.

#### Parameters

- `tools` (`java.util.Map<ToolSpecification,ToolExecutor>`)
