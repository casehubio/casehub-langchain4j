# io.casehub.langchain4j.governance.gate.WorkTokenProvider

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `interface`

The bearer token for calls to a remote casehub-work service on behalf of a tenant. casehub-work takes
the tenant from the token, so each tenant needs its own.

## Methods

### `public static io.casehub.langchain4j.governance.gate.WorkTokenProvider single(java.lang.String tenancyId, java.lang.String token)`

One token for one tenant; every other tenant gets none.

#### Parameters

- `tenancyId` (`java.lang.String`)
- `token` (`java.lang.String`)

### `public abstract java.util.Optional<java.lang.String> token(java.lang.String tenancyId)`

The token whose principal belongs to this tenant; empty when this application has none.

#### Parameters

- `tenancyId` (`java.lang.String`)
