# io.casehub.langchain4j.governance.gate.WorkItemApiGateway

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `class`

`WorkItemGateway` over an in-process casehub-work `WorkItemApi`.

## Fields

### `PAGE` (`int`)

### `api` (`WorkItemApi`)

## Constructors

### `public WorkItemApiGateway(WorkItemApi api)`

#### Parameters

- `api` (`WorkItemApi`)

## Methods

### `public void addLabel(java.util.UUID id, java.lang.String path, java.lang.String appliedBy, java.lang.String tenancyId)`

#### Parameters

- `id` (`java.util.UUID`)
- `path` (`java.lang.String`)
- `appliedBy` (`java.lang.String`)
- `tenancyId` (`java.lang.String`)

### `public io.casehub.langchain4j.governance.gate.GateItem create(WorkItemCreateRequest request, java.lang.String tenancyId)`

#### Parameters

- `request` (`WorkItemCreateRequest`)
- `tenancyId` (`java.lang.String`)

### `public java.util.List<io.casehub.langchain4j.governance.gate.GateItem> findByLabel(java.lang.String label, java.lang.String tenancyId)`

#### Parameters

- `label` (`java.lang.String`)
- `tenancyId` (`java.lang.String`)

### `static io.casehub.langchain4j.governance.gate.GateItem toGateItem(WorkItemView view)`

#### Parameters

- `view` (`WorkItemView`)
