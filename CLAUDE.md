# CLAUDE.md

**Name:** casehub-langchain4j

## CaseHub Platform Context

This repo is one of 31 in the CaseHub platform — a multi-repo Quarkus/Java
infrastructure stack for accountable multi-agent AI systems. You are working
in ONE repo. Other repos own adjacent capabilities. Before designing anything,
check what already exists and where boundaries are.

**Pre-release discipline:**
- Best design is paramount — APIs can change across repos. No backward compatibility constraints.
- Right work in the right repo. Check platform docs first: does this already exist? Is this the right owner?
- Check decisions against the platform for coherence. Don't reinvent what another repo provides.

**Documentation — read via parent, write locally:**

Read all docs — including this repo's — through parent:
- `../parent/docs/INDEX.md` — start here, links to every repo and topic
- `../parent/docs/brief/PLATFORM-BRIEF.md` — full capability catalog
- `../parent/docs/repos/<name>/` — any repo's guides via submodule
- GitHub fallback: `https://raw.githubusercontent.com/casehubio/parent/main/docs/`

Parent aggregates all 31 repos as submodules under `docs/repos/<name>/`.
That includes this repo — don't follow links back into your own repo
through parent; you're already here.

Parent is READ-ONLY. Never commit or write to parent.

Write guide updates to this repo's local copies:
- `docs/guides/consumer-guide.md`
- `docs/guides/contributor-guide.md`

CI syncs local guides into parent's copies automatically.

---

## Project Type

**Type:** java
**Stage:** pre-release

---

## What This Is

Enterprise enrichment for LangChain4j. Adds audit, tenancy, and governance to existing
langchain4j applications without replacing their chosen providers or stores.

Three decorators (wrap existing LC4j beans) and one implementation (hybrid search).

---

## Work Tracking

**Issue tracking:** enabled
**Repository:** casehubio/casehub-langchain4j

All commits reference an issue — `Refs #N` or `Closes #N`.

---

## Build & Test

```bash
mvn install -DskipTests -q              # install all modules
mvn clean test                           # full test suite
mvn clean test -pl audit-core            # single module
```

**Versions:** Quarkus `3.39.3`, LangChain4j `1.19.0`, Spring Boot `4.1.1`

---

## Module Structure

| Group | Core | Quarkus | Spring |
|---|---|---|---|
| audit | audit-core | audit | audit-spring |
| tenancy | tenancy-core | tenancy | tenancy-spring |
| governance | governance-core | governance | governance-spring |
| hybrid-search | hybrid-search-core | hybrid-search | hybrid-search-spring |

Plus: `bom` (BOM), `examples` (not published).

---

## Design Specs

Full design documentation in the engine repository:
`https://github.com/casehubio/engine/tree/main/docs/specs/casehub-langchain4j/`

---

## IntelliJ MCP Tools

Two servers available: `mcp__intellij__*` and `mcp__intellij-index__*`. Prefer
IntelliJ over Bash for all code navigation. Check availability at session start.
