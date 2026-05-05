---
name: begin
description: Initiate an A.L.I.C.E. work session. Use at the start of every session to load project state and orient the conversation.
---

First, run `git pull` in the terminal to ensure the local repository is up to date with the remote.

Then, read the following files in order:
1. `.github/copilot-instructions.md` — repository-specific Copilot behavior and style guidance
2. `AGENTS.md` — project-level agent operating guidance
3. `memory/project-state.md` — current phase, focus, open questions, blockers
4. `memory/team.md` — member ownership and roles
5. `memory/index.md` — map of all knowledge artifacts

Then output a session brief in this format:

---
**Session Brief**
- **Phase:** [current phase + deadline]
- **Last session:** [first entry's summary from the YAML Session Log block at the bottom of project-state.md]
- **Today's likely focus:** [inferred from Current Focus + Open Questions]
- **Open questions:** [bullet list]
- **Blockers:** [or "None"]

**Suggested context to load:** [domain files relevant to today's focus, based on index.md]

Load any of the above? (yes / specify / skip)
---

If the user says yes or specifies an area, read the relevant file(s) from docs/areas/ and confirm loaded.

Note: project-state.md shows only the last 5 sessions. For older history use `/read-history` to load memory/session-log.md.

Then ask: "What are we working on today?"

