# io.casehub.langchain4j.governance.gate.CallFingerprint

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `class`

Identifies one tool call independently of how the model formatted it: the same tenant, tool and
arguments always give the same fingerprint, whatever the key order or spacing of the JSON.

## Fields

### `MAP` (`TypeReference<java.util.LinkedHashMap<java.lang.String,java.lang.Object>>`)

### `MAPPER` (`ObjectMapper`)

Strict on purpose: duplicate keys and trailing content are refused, and numbers keep their
exact value, so the arguments the gate approves are exactly the arguments the tool receives —
even when a wrapped executor forwards the raw JSON to another parser.

## Constructors

### `private CallFingerprint()`

## Methods

### `private static java.lang.String canonicalJson(java.util.Map<java.lang.String,java.lang.Object> arguments)`

#### Parameters

- `arguments` (`java.util.Map<java.lang.String,java.lang.Object>`)

### `public static java.lang.String of(java.lang.String tenancyId, java.lang.String toolName, java.util.Map<java.lang.String,java.lang.Object> arguments)`

Lowercase hex SHA-256 of the tenant, tool and canonical-JSON arguments, each prefixed with its
length so no part can shift into its neighbour.

#### Parameters

- `tenancyId` (`java.lang.String`)
- `toolName` (`java.lang.String`)
- `arguments` (`java.util.Map<java.lang.String,java.lang.Object>`)

### `public static java.util.Map<java.lang.String,java.lang.Object> parseArguments(java.lang.String json)`

Parses the model's tool-call arguments.

#### Parameters

- `json` (`java.lang.String`)

#### Returns

the arguments by name; empty for null or blank input

#### Throws

- `IllegalArgumentException` — when the input is not a JSON object

### `private static java.lang.String part(java.lang.String value)`

#### Parameters

- `value` (`java.lang.String`)
