# REL — durable memory

Append-only memory the Orchestrator reads so the loop never re-hits a resolved wall blindly.

- **`log.md`** — written by `orchestrator/loop.ps1` on every ACCEPTED Work Order: which gates went
  green, how many artifacts were hashed into provenance.
- **`escalations.md`** — written when the Convergence Controller exhausts a Work Order's attempts.
  Each entry states the blocking flags and what the Director must rule on (re-scope, supply a
  missing transform, or accept a justified deferral). When the Director rules, append the
  resolution beneath the escalation so the decision is remembered.

These files are created on first use; both are safe to read at any time. Provenance (the
machine-readable audit) lives in `../provenance/`; this directory is the human narrative.
