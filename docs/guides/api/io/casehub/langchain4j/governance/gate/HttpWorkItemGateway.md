# io.casehub.langchain4j.governance.gate.HttpWorkItemGateway

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `class`

`WorkItemGateway` over a remote casehub-work service's REST endpoints
(`<baseUrl>/api/work/items/list-all`, `create`, `add-label/{id`}).

<p>casehub-work takes the tenant from the caller's token, so every call sends the bearer token
`WorkTokenProvider` gives for the call's tenant; a tenant without one is refused before any
request. Non-2xx responses, I/O failures and timeouts throw `WorkItemGatewayException`, which
the gate turns into a refusal. A status this client does not know maps to `null` — still waiting.

## Fields

### `MAPPER` (`ObjectMapper`)

### `MAX_PAGES` (`int`)

A server still answering `hasMore` after this many pages is treated as broken.

### `PAGE` (`int`)

### `base` (`java.net.URI`)

### `client` (`java.net.http.HttpClient`)

### `timeout` (`java.time.Duration`)

### `tokens` (`io.casehub.langchain4j.governance.gate.WorkTokenProvider`)

## Constructors

### `public HttpWorkItemGateway(java.net.URI baseUrl, io.casehub.langchain4j.governance.gate.WorkTokenProvider tokens, java.time.Duration timeout)`

#### Parameters

- `baseUrl` (`java.net.URI`)
- `tokens` (`io.casehub.langchain4j.governance.gate.WorkTokenProvider`)
- `timeout` (`java.time.Duration`)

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

### `private static java.lang.String encode(java.lang.String value)`

#### Parameters

- `value` (`java.lang.String`)

### `public java.util.List<io.casehub.langchain4j.governance.gate.GateItem> findByLabel(java.lang.String label, java.lang.String tenancyId)`

#### Parameters

- `label` (`java.lang.String`)
- `tenancyId` (`java.lang.String`)

### `static ObjectMapper mapper()`

The JSON mapping both ends of the casehub-work REST API use: ISO-8601 instants, unknown fields ignored.

### `private static T read(java.lang.String body, java.lang.Class<T> type)`

#### Parameters

- `body` (`java.lang.String`)
- `type` (`java.lang.Class<T>`)

### `private java.net.http.HttpRequest.Builder request(java.lang.String path, java.util.Map<java.lang.String,java.lang.String> query)`

#### Parameters

- `path` (`java.lang.String`)
- `query` (`java.util.Map<java.lang.String,java.lang.String>`)

### `private java.lang.String send(java.lang.String tenancyId, java.net.http.HttpRequest.Builder builder, int expected)`

#### Parameters

- `tenancyId` (`java.lang.String`)
- `builder` (`java.net.http.HttpRequest.Builder`)
- `expected` (`int`)

### `private static io.casehub.langchain4j.governance.gate.GateItem toGateItem(io.casehub.langchain4j.governance.gate.HttpWorkItemGateway.Item item)`

An item the gate cannot use (missing, or without an ID) makes the whole response unreadable.

#### Parameters

- `item` (`io.casehub.langchain4j.governance.gate.HttpWorkItemGateway.Item`)

### `private static io.casehub.langchain4j.governance.gate.WorkItemGatewayException unreadable(java.lang.String what, java.lang.Exception cause)`

#### Parameters

- `what` (`java.lang.String`)
- `cause` (`java.lang.Exception`)
