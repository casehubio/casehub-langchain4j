# io.casehub.langchain4j.governance.gate.RiskPort

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `interface`

Decides whether a tool call may run on its own or needs a human's approval.

## Methods

### `public abstract io.casehub.langchain4j.governance.gate.RiskVerdict classify(io.casehub.langchain4j.governance.gate.GatedToolCall call)`

#### Parameters

- `call` (`io.casehub.langchain4j.governance.gate.GatedToolCall`)
