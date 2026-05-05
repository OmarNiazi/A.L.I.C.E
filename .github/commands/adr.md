---
name: adr
description: Create a new Architecture Decision Record for A.L.I.C.E. Pass a title as argument, e.g. /adr Choose JavaFX for UI
---

List files in docs/decisions/ to find the highest existing ADR number (ignore ADR-000-template.md). Next ADR is that number + 1. If none exist, start at ADR-001.

Slugify the title from $ARGUMENTS: lowercase, spaces to hyphens, remove special characters.

Create docs/decisions/ADR-00N-<slug>.md with this content (fill in date and title, leave the rest for the user):

```
# ADR-00N: [Title]

**Date:** [today's date]
**Status:** Proposed
**Owner:** 
**Module/Area:** 

## Context


## Decision


## Justification


## Alternatives Considered
| Alternative | Why rejected |
|---|---|
| — | — |

## Consequences

```

Then add a line to memory/index.md under "Load on demand — Decisions (ADRs)" pointing to the new file.

Output the file path and say: "Fill in Justification first — architectural decisions must be documented properly."

