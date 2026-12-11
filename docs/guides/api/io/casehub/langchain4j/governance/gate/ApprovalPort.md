# io.casehub.langchain4j.governance.gate.ApprovalPort

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `interface`

Where approval requests for tool calls are created and looked up.

## Methods

### `public abstract io.casehub.langchain4j.governance.gate.ApprovalRequest create(io.casehub.langchain4j.governance.gate.GatedToolCall call, java.lang.String fingerprint, io.casehub.langchain4j.governance.gate.RiskVerdict.Gate gate)`

Opens a new request for the call.

#### Parameters

- `call` (`io.casehub.langchain4j.governance.gate.GatedToolCall`)
- `fingerprint` (`java.lang.String`)
- `gate` (`io.casehub.langchain4j.governance.gate.RiskVerdict.Gate`)

### `public abstract java.util.Optional<io.casehub.langchain4j.governance.gate.ApprovalRequest> latest(java.lang.String tenancyId, java.lang.String fingerprint)`

The newest request for this call fingerprint in this tenant, if any.

#### Parameters

- `tenancyId` (`java.lang.String`)
- `fingerprint` (`java.lang.String`)

### `public abstract void markUsed(io.casehub.langchain4j.governance.gate.ApprovalRequest request, java.lang.String tenancyId)`

Records that an approved request has authorised its one execution.

#### Parameters

- `request` (`io.casehub.langchain4j.governance.gate.ApprovalRequest`)
- `tenancyId` (`java.lang.String`)
