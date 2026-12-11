# io.casehub.langchain4j.governance.TrustPort

**Package:** `io.casehub.langchain4j.governance`

**Kind:** `interface`

What `GovernanceAgentListener` needs from a trust system: read an agent's current score,
and report how an invocation ended. `LedgerTrustPort` adapts the CaseHub ledger to it.

## Methods

### `public abstract void recordOutcome(java.lang.String agentName, java.util.UUID subjectId, boolean success, java.lang.String tenancyId)`

Reports the outcome of one invocation.

#### Parameters

- `agentName` (`java.lang.String`)
- `subjectId` (`java.util.UUID`) — the ledger subject of the conversation the invocation belongs to
- `success` (`boolean`) — `true` when the invocation completed, `false` when it failed
- `tenancyId` (`java.lang.String`)

### `public abstract java.util.OptionalDouble score(java.lang.String agentName)`

The agent's current trust score, or empty when it has none yet.

#### Parameters

- `agentName` (`java.lang.String`)
