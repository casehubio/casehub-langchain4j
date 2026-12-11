# io.casehub.langchain4j.governance.gate.WorkItemGateway

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `interface`

The casehub-work operations `WorkItemApprovalPort` needs: in-process through
`WorkItemApiGateway`, or over REST through `HttpWorkItemGateway`.

## Methods

### `public abstract void addLabel(java.util.UUID id, java.lang.String path, java.lang.String appliedBy, java.lang.String tenancyId)`

#### Parameters

- `id` (`java.util.UUID`)
- `path` (`java.lang.String`)
- `appliedBy` (`java.lang.String`)
- `tenancyId` (`java.lang.String`)

### `public abstract io.casehub.langchain4j.governance.gate.GateItem create(WorkItemCreateRequest request, java.lang.String tenancyId)`

#### Parameters

- `request` (`WorkItemCreateRequest`)
- `tenancyId` (`java.lang.String`)

### `public abstract java.util.List<io.casehub.langchain4j.governance.gate.GateItem> findByLabel(java.lang.String label, java.lang.String tenancyId)`

Every WorkItem of the tenant carrying the label, across all pages, in no particular order.

#### Parameters

- `label` (`java.lang.String`)
- `tenancyId` (`java.lang.String`)
