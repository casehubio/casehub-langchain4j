# io.casehub.langchain4j.governance.LedgerTrustPort

**Package:** `io.casehub.langchain4j.governance`

**Kind:** `class`

`TrustPort` backed by the CaseHub ledger: scores come from `TrustScoreSource`, and
outcomes are recorded through `OutcomeRecorder` as `SOUND` (completed) or
`FLAGGED` (failed) attestations on the global capability.

<p>Agents are identified as `agent:<name>` — the same actor ID the audit entries use.

## Fields

### `ATTESTOR_ID` (`java.lang.String`)

The attestor named on every outcome. Set explicitly so recording does not depend on the
ledger's `casehub.ledger.outcome.default-attestor-id` setting.

### `DEFAULT_CONFIDENCE` (`double`)

Default weight of one agent invocation as trust evidence.

### `confidence` (`double`)

### `recorder` (`OutcomeRecorder`)

### `source` (`TrustScoreSource`)

## Constructors

### `public LedgerTrustPort(TrustScoreSource source, OutcomeRecorder recorder, double confidence)`

#### Parameters

- `source` (`TrustScoreSource`)
- `recorder` (`OutcomeRecorder`)
- `confidence` (`double`) — weight of one invocation as evidence, in `(0.0, 1.0]`

## Methods

### `private static java.lang.String actorId(java.lang.String agentName)`

#### Parameters

- `agentName` (`java.lang.String`)

### `public void recordOutcome(java.lang.String agentName, java.util.UUID subjectId, boolean success, java.lang.String tenancyId)`

#### Parameters

- `agentName` (`java.lang.String`)
- `subjectId` (`java.util.UUID`)
- `success` (`boolean`)
- `tenancyId` (`java.lang.String`)

### `public java.util.OptionalDouble score(java.lang.String agentName)`

#### Parameters

- `agentName` (`java.lang.String`)
