# io.casehub.langchain4j.governance.gate.GatedAction

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `annotation`

Declares the action type a `@Tool` method performs, as the CaseHub risk classifiers know
it — for example `"account.freeze"`. Without it the tool name is used. Tool names cannot
contain dots, so a tool that should match an existing classifier rule needs this annotation.

## Methods

### `public abstract java.lang.String value()`

The action type passed to the risk classifiers as `PlannedAction.actionType()`.
