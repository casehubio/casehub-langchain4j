<!-- GENERATED FILE — do not edit directly.
     Edit claude-md.yaml in this repo + platform.yaml in parent,
     then run: python3 ../parent/docs/claude-md/generate.py
     Source: docs/claude-md/template.md + platform.yaml + claude-md.yaml -->

# CLAUDE.md

**Name:** casehub-langchain4j

## CaseHub Platform Context

**This repo:** LangChain4j integration bridge

**CaseHub** is a 31-repo Quarkus/Java platform for accountable multi-agent AI systems.
Four tiers:
- **Foundation:** platform, ledger, work, qhorus, eidos, neocortex, connectors, worker, ras, desiredstate, iot, pages, mosaic
- **Orchestration:** engine
- **Integration:** agency, claudony, workers, openclaw, ops, chat-app, casehub-langchain4j
- **Applications:** aml, clinical, devtown, life, drafthouse, quarkmind, soc, fsitrading, scaffold

This repo sits in the **integration** tier.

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
**Stack:** Java 21, Quarkus 3.39.3, LangChain4j 1.19.0, Spring Boot 4.1.1

---

## Work Tracking

**Issue tracking:** enabled
**Repository:** casehubio/casehub-langchain4j

All commits reference an issue — `Refs #N` or `Closes #N`. Before implementation,
check for an active issue. If none, run issue-workflow Phase 1 first.

---

## Documentation Index

| Topic | Document | Section |
|-------|----------|---------|
| Module architecture & CDI conventions | `docs/guides/contributor-guide.md` | §Module Architecture |
| Spring conventions & auto-configuration | `docs/guides/contributor-guide.md` | §Spring Conventions |
| Test conventions | `docs/guides/contributor-guide.md` | §Test Conventions |
| Getting started & module reference | `docs/guides/consumer-guide.md` | §Getting Started |
| Audit module (tamper-evident LLM call trail) | `docs/guides/consumer-guide.md` | §audit |
| Tenancy module (tenant isolation) | `docs/guides/consumer-guide.md` | §tenancy |
| Governance module (trust gate for tool calls) | `docs/guides/consumer-guide.md` | §governance |
| Hybrid search (neocortex retrieval) | `docs/guides/consumer-guide.md` | §hybrid-search |
| CBR memory (case-based reasoning) | `docs/guides/consumer-guide.md` | §cbr-memory |
| Simulation (corpus-driven tests) | `docs/guides/consumer-guide.md` | §simulation |
| Configuration reference | `docs/guides/consumer-guide.md` | §Configuration Reference |

---

## Build & Test

```bash
mvn install -DskipTests -q              # install all modules
mvn clean test                           # full test suite
mvn clean test -pl audit-core            # single module
```

**Versions:** Quarkus `3.39.3`, casehub `0.4-SNAPSHOT`. Bump together across all repos.

---

## What This Is

Enterprise enrichment for LangChain4j. Adds audit, tenancy, and governance to existing
langchain4j applications without replacing their chosen providers or stores.

Three decorators (wrap existing LC4j beans) and one implementation (hybrid search).


---

## Design Specs

Full design documentation in the engine repository:
`https://github.com/casehubio/engine/tree/main/docs/specs/casehub-langchain4j/`


---

## IntelliJ MCP Tools

Two servers available: `mcp__intellij__*` and `mcp__intellij-index__*`. Prefer IntelliJ over Bash for all code navigation. Check availability at session start.


---

## Writing Style Guide

Blog and diary entries: load `~/claude-workspace/writing-styles/blog-technical.md` before drafting.
