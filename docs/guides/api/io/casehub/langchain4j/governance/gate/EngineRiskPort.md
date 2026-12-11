# io.casehub.langchain4j.governance.gate.EngineRiskPort

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `class`

`RiskPort` backed by engine's `ActionRiskClassifier` — the same risk rules engine
applies to case workers. Pass the combined chain of `@RiskClassifier` beans.

<p>A gate is only routable when it names a fixed, non-empty set of approver groups and needs a
single approver; anything else is `RiskVerdict.Unroutable`, so the call is refused rather
than sent to an approval request anyone could approve.

## Fields

### `classifier` (`ActionRiskClassifier`)

## Constructors

### `public EngineRiskPort(ActionRiskClassifier classifier)`

#### Parameters

- `classifier` (`ActionRiskClassifier`)

## Methods

### `public io.casehub.langchain4j.governance.gate.RiskVerdict classify(io.casehub.langchain4j.governance.gate.GatedToolCall call)`

#### Parameters

- `call` (`io.casehub.langchain4j.governance.gate.GatedToolCall`)
