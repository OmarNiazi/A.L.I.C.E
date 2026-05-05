---
name: handoff
description: Close an A.L.I.C.E. work session. Use at the end of every session to summarise what happened and update project state for the next session.
---
First, run this command to get the exact current timestamp:

```bash
powershell -Command "Get-Date -Format 'yyyy-MM-dd HH:mm'"
```

Use the output as `[timestamp]` in all steps below.

---

## Step 1 — Collect session summary

Ask the user to confirm:

1. What was accomplished this session (2-4 lines for project-state, 1-3 lines for session-log)?
2. What changed in: Current Focus / Open Questions / Blockers?
3. Did the Phase change?

---

## Step 2 — Prepend to memory/session-log.md

Insert a new YAML entry at the TOP of the ```yaml block. Never truncate old entries.

```yaml
- date: "[timestamp]"
  summary: |
    [line 1 — main focus]
    [line 2 — key output or decision, if any]
    [line 3 — optional]
```

---

## Step 3 — Update memory/project-state.md (surgical, not full rewrite)

Only edit the fields that actually changed this session:

- **Always:** prepend a new YAML entry to the Session Log block, drop the 6th entry if present
- **If focus changed:** update `## Current Focus`
- **If questions changed:** add new ones, remove resolved ones from `## Open Questions`
- **If blockers changed:** update `## Blockers`
- **If phase changed:** update `## Phase`
- **Do not touch** fields that did not change

Session Log entry format (2-4 lines):

```yaml
- date: "[timestamp]"
  summary: |
    [line 1]
    [line 2]
    [line 3 — optional]
    [line 4 — optional]
```

---

## Step 4 — Sync memory/index.md

Check for any files in the project that are not yet listed in memory/index.md:

- List files in `docs/areas/`, `docs/decisions/`, `memory/`
- Compare against entries in memory/index.md
- For any missing file, add it to the correct section in memory/index.md with a one-line description
- Do this automatically — do not ask the user

---

## Step 5 — Git Sync & Commit

Safely sync with the remote repository and commit the session's work:

1. Run `git stash` to safely store local modifications.
2. Run `git pull` to fetch and integrate remote changes.
3. Run `git stash pop` to re-apply local modifications.
4. **Important**: If step 3 results in a merge conflict, stop and resolve the conflict before proceeding.
5. Run `git add .`
6. Run `git commit -m "[chore, or whatever we have completed]: [commit message propotional to work done. Ranges from brief 1 line summary to detailed 100 word paragraph explaning changes]"` (replace with actual summary).
7. Run `git push` to upload the changes.

---

Output: "Handoff complete and pushed to remote. Next session start with `/begin`."

