# Agents

Read [BRIEF.md](BRIEF.md) first: it is the source of truth for scope, constraints and done criteria.

- Do not decide an item from "Questions ouvertes" on your own: ask the owner.
- Validate any NDEF/CBOR encoding against the official test vectors of OpenPrintTag/openprinttag-specification (`tests/encode_decode/`).

## Development workflow

Claude plans, Codex writes the code.

1. **Claude** writes the implementation plan (tasks, files, tests, acceptance checks) from BRIEF.md and gets it validated by the owner.
2. **Claude delegates code writing to Codex**: each plan task goes to a Codex worker (in Orca: `orca orchestration worker-start --agent codex ...`) with the task, its acceptance checks and a pointer to BRIEF.md. Claude does not write the application code itself.
3. **Claude reviews** what Codex delivers against the plan and the brief (tests green, done criteria met), sends fixes back to Codex, and reports to the owner.
