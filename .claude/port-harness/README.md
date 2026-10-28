# Port Harness — the closed loop, made operational

This is the executable spine of the **Automation Architecture** design
(`C:\WPAI\AI-Research\AutomationLab\Automation Architecture\`), instantiated for the Astral Sorcery
**1.16.5 -> 1.20.1 Forge** port. It is **fail-safe**: nothing is marked ACCEPTED unless the
compiler, the linters, the schema validator, and the game all sign off; anything that can't be
made green halts and escalates to you (the Director) with a precise flag.

Design node -> file mapping:

| Architecture node | Here |
|---|---|
| Verification Ladder / AST_LSP | `gates/run-gates.ps1` + `gates/gate-config.json` |
| Convergence Controller | `orchestrator/loop.ps1` |
| Port Manifest | `manifest.json` (`tools/build-manifest.ps1`) |
| Coverage Ledger | `coverage.json` (`tools/reconcile-coverage.ps1`) |
| Work Order / Flag / Transform Record | `work-orders/` `flags/` `provenance/` |
| Smart Library / REL / Reference Source | `smart-library/` `rel/` `.claude/reference/AstralSorcery-1.16/` |

All contracts are JSON (see `CONTRACTS.md`). Scripts are dependency-free PowerShell 5.1+.

## Bootstrap (Phase 0)

```powershell
cd C:\WPAI\Gaming\Minecraft\Mods-1.20.1-Forge\Astral_Sorcery_Port\.claude\port-harness
./tools/verify-harness.ps1                       # non-destructive wiring check
./tools/build-manifest.ps1                       # scan the 1.16.5 reference -> manifest.json (records targetExists)
./gates/run-gates.ps1 -Phase phase0-toolchain    # prove the gates run green on current HEAD
./tools/match-identity.ps1                        # resolve ported-but-renamed/moved files -> identity-matches.json
./tools/reconcile-coverage.ps1                   # truthful ledger (passed/deferred/exists_unverified/pending)
```

`match-identity.ps1` deflates false `pending` for a mid-flight port: exact-path matching misses
classes ported under a renamed/moved file (e.g. the `Tile*`->`*BlockEntity` family). It writes
`identity-matches.json`, which `reconcile-coverage.ps1` consults. The `pending` count is an UPPER
BOUND on remaining work — restructured subsystems (registry/network) can still show as pending
when they exist under names the matcher doesn't model. The gates, not the ledger, are truth.

## The inner loop (per Work Order)

The Executor (LLM/human) applies transforms; `loop.ps1` is the bounded state machine around it.

```
1. Author work-orders/WO-####.json (scope = manifest ids, acceptanceGates, references).
2. Executor edits the port to satisfy it.
3. ./orchestrator/loop.ps1 -WorkOrderId WO-####
     -> passed         : provenance written; run reconcile-coverage.ps1
     -> needs_revision : read flags/, fix the ROOT cause, GOTO 2 (don't repeat the rejected fix)
     -> escalated      : attempts exhausted; see rel/escalations.md; Director rules
```

## Delivery (Phase 5)

```powershell
./gates/run-gates.ps1 -Phase phase5-integration   # full build + GameTests on the whole assembly
./tools/reconcile-coverage.ps1 -Delivery          # exits non-zero unless 100% passed/justified-deferred
```

## Verifying the system itself (the fail-safe proof)

Wiring and a clean run prove the happy path. To prove it **won't ship broken**, confirm the gates
actually reject — do this on a throwaway branch/stash so the live source is never left dirty:

1. **Toolchain self-check** — `run-gates.ps1 -Phase phase0-toolchain` is green on clean HEAD.
2. **Fault injection** (on a stash/branch you will discard):
   - introduce a compile error -> `run-gates.ps1 -Gates compile` must FAIL and write a `FLAG-*` of
     category `unresolved-symbol`/`signature-change`.
   - introduce a Checkstyle violation -> `-Gates checkstyle` must FAIL.
   - corrupt a generated recipe JSON -> `-Gates datagen` must FAIL with `data-validation`.
   In each case the artifact is **not** accepted, and after `maxAttempts` `loop.ps1` writes an
   **escalation** instead of advancing. That is the literal guarantee.
3. **Coverage refusal** — with any entry still `pending`, `reconcile-coverage.ps1 -Delivery` exits
   non-zero (no silent drops).
4. **Idempotency** — re-running an accepted Work Order from clean state reproduces the same
   provenance `contentHash`.
5. `git checkout`/`git stash pop --drop` to discard the injected faults.

## Invariants this harness enforces

Separation of powers (Executor writes, gates approve) · fail-closed default · no silent drops ·
deterministic ground truth · bounded loops + escalation · provenance + idempotency · integration
gate · evidence-backed memory · Director-in-the-loop. See the vault design for the full rationale.
