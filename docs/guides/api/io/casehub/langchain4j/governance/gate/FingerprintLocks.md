# io.casehub.langchain4j.governance.gate.FingerprintLocks

**Package:** `io.casehub.langchain4j.governance.gate`

**Kind:** `class`

Serialises gate decisions for the same call inside this JVM.

## Fields

### `locks` (`java.util.concurrent.ConcurrentHashMap<java.lang.String,io.casehub.langchain4j.governance.gate.FingerprintLocks.Entry>`)

## Constructors

### `FingerprintLocks()`

## Methods

### `T withLock(java.lang.String fingerprint, java.util.function.Supplier<T> action)`

#### Parameters

- `fingerprint` (`java.lang.String`)
- `action` (`java.util.function.Supplier<T>`)
