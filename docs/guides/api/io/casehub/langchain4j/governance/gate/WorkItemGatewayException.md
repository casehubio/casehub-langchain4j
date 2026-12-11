# io.casehub.langchain4j.governance.gate.WorkItemGatewayException

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `class`

A remote casehub-work call failed. Carries the HTTP status, never the response body or the token.

## Fields

### `status` (`int`)

## Constructors

### `public WorkItemGatewayException(java.lang.String message, int status, java.lang.Throwable cause)`

#### Parameters

- `message` (`java.lang.String`)
- `status` (`int`)
- `cause` (`java.lang.Throwable`)

## Methods

### `public int status()`

The HTTP status, or `-1` for an I/O failure or timeout.
