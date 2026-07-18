#!/usr/bin/env python3
"""
Astral Sorcery playtest orchestrator.

Coordinates the in-game test harness into an autonomous, FAIL-CLOSED test/repair loop:

  boot -> run a harness scenario in the real client -> stream [PLAYTEST_METRIC] lines
       -> evaluate against a scenario's .expect.json
       -> (on failure, if enabled) propose a fix via an LLM, APPLY it, run the full gate ladder
          (compile + checkstyle + spotbugs + 28 GameTests) AND re-run the scenario, then ACCEPT
          only if everything passes, else git-revert. Never ships an unverified change.

Design decisions (deliberately different from a naive orchestrator):
  * Visual capture is the harness's in-game Screenshot.grab (framebuffer), not an OS window grab —
    it works regardless of window focus/occlusion and captures no chrome.
  * Readiness is detected by polling the harness output for markers, never a fixed sleep.
  * The LLM step is OPTIONAL and gated: with no API key it just writes the failure context for a
    human/agent; with a key, any proposed change must survive the gate ladder + a re-observe or it
    is reverted. This is the "verify" half that makes auto-repair safe.

Usage:
  python orchestrator.py run     <scenario.json>                # run, print metrics
  python orchestrator.py check   <scenario.json>                # run, evaluate vs <scenario>.expect.json
  python orchestrator.py gates                                  # just run the gate ladder
  python orchestrator.py repair  <scenario.json> --files a.java,b.java [--max-attempts 3]
  python orchestrator.py gif     <clip_name>                    # assemble recorded frames into a GIF

Env: ANTHROPIC_API_KEY (optional, for `repair`). ORCH_MODEL overrides the model id.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path

# ── Paths / config ───────────────────────────────────────────────────────────
REPO = Path(__file__).resolve().parents[2]           # .../Astral_Sorcery_Port
PLAYTEST_DIR = REPO / ".claude" / "playtest"
RUN_DIR = REPO / "run"
HARNESS_OUT = RUN_DIR / "harness-out"
SCENARIO_TARGET = RUN_DIR / "harness-scenario.json"  # what runClientHarness reads
SCREENSHOTS = HARNESS_OUT / "screenshots"
JDK17 = Path.home() / ".gradle" / "jdks" / "eclipse_adoptium-17-amd64-windows" / "jdk-17.0.19+10"
MODEL = os.environ.get("ORCH_MODEL", "claude-opus-4-8")
METRIC_RE = re.compile(r"\[PLAYTEST_METRIC\]\s*([A-Za-z0-9_]+)=(.*)")
HARNESS_TIMEOUT = 420
GATE_TIMEOUT = 600


def _env():
    env = dict(os.environ)
    if JDK17.exists():
        env["JAVA_HOME"] = str(JDK17)
    return env


def gradle(args, timeout, tee=False):
    """Run a gradlew task; returns (returncode, combined_output)."""
    gradlew = REPO / ("gradlew.bat" if os.name == "nt" else "gradlew")
    cmd = (["cmd", "/c", str(gradlew)] if os.name == "nt" else [str(gradlew)]) + list(args) \
        + ["--console=plain", "--no-daemon"]
    proc = subprocess.Popen(cmd, cwd=str(REPO), env=_env(), stdout=subprocess.PIPE,
                            stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")
    lines = []
    start = time.time()
    for line in proc.stdout:
        lines.append(line)
        if tee:
            # Guard against the Windows console codec (cp1252) choking on stray chars in game output.
            sys.stdout.write(line.encode(sys.stdout.encoding or "utf-8", "replace")
                             .decode(sys.stdout.encoding or "utf-8", "replace"))
        if time.time() - start > timeout:
            proc.kill()
            lines.append("\n[orchestrator] TIMEOUT — killed\n")
            break
    proc.wait()
    return proc.returncode, "".join(lines)


# ── Scenario run + metric parsing ────────────────────────────────────────────
def parse_metrics(text):
    metrics = {}
    for m in METRIC_RE.finditer(text):
        metrics[m.group(1)] = m.group(2).strip()
    return metrics


def run_scenario(scenario: Path, tee=True):
    """Copy the scenario into place, run the harness client, return parsed metrics + artifacts."""
    if not scenario.exists():
        raise FileNotFoundError(f"scenario not found: {scenario}")
    if HARNESS_OUT.exists():
        shutil.rmtree(HARNESS_OUT, ignore_errors=True)
    HARNESS_OUT.mkdir(parents=True, exist_ok=True)
    SCENARIO_TARGET.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(scenario, SCENARIO_TARGET)
    print(f"[orchestrator] running scenario {scenario.name} ...")
    code, out = gradle(["runClientHarness"], HARNESS_TIMEOUT, tee=tee)

    metrics = parse_metrics(out)
    # The game's System.out.println and logger both land in run/logs/latest.log, which is the most
    # reliable metric source; merge it in (and harness.log) so we never miss an emitted metric.
    for extra in (RUN_DIR / "logs" / "latest.log", HARNESS_OUT / "harness.log"):
        if extra.exists():
            for k, v in parse_metrics(extra.read_text(encoding="utf-8", errors="replace")).items():
                metrics.setdefault(k, v)

    shots = sorted(str(p.relative_to(REPO)) for p in SCREENSHOTS.glob("*.png")) if SCREENSHOTS.exists() else []
    return {"returncode": code, "metrics": metrics, "screenshots": shots, "output": out}


# ── Expectation evaluation ───────────────────────────────────────────────────
def load_expectations(scenario: Path):
    exp = scenario.with_suffix(".expect.json")
    return json.loads(exp.read_text(encoding="utf-8")) if exp.exists() else {}


def evaluate(metrics, expectations):
    """expectations: {KEY: {"eq"|"min"|"max"|"ne": number}}. Returns list of failure strings."""
    failures = []
    for key, rule in expectations.items():
        if key not in metrics:
            failures.append(f"{key}: MISSING (expected {rule})")
            continue
        try:
            val = float(metrics[key])
        except ValueError:
            failures.append(f"{key}={metrics[key]!r}: not numeric (expected {rule})")
            continue
        for op, target in rule.items():
            if op == "eq" and val != target:
                failures.append(f"{key}={val} != {target}")
            elif op == "ne" and val == target:
                failures.append(f"{key}={val} should != {target}")
            elif op == "min" and val < target:
                failures.append(f"{key}={val} < min {target}")
            elif op == "max" and val > target:
                failures.append(f"{key}={val} > max {target}")
    return failures


# ── Gate ladder ──────────────────────────────────────────────────────────────
def run_gates():
    print("[orchestrator] running gate ladder (compile, checkstyle, spotbugs, gametests) ...")
    code, out = gradle(["checkstyleMain", "spotbugsMain", "runGameTestServer"], GATE_TIMEOUT)
    ok = code == 0 and "All " in out and "required tests passed" in out
    return ok, out


# ── Git helpers (fail-closed reversibility) ──────────────────────────────────
def git(args):
    return subprocess.run(["git", *args], cwd=str(REPO), capture_output=True, text=True)


def git_revert(files):
    for f in files:
        git(["checkout", "--", f])


# ── LLM fix proposal (optional) ──────────────────────────────────────────────
REALITY = """\
Target: Minecraft Forge 1.20.1 (NOT 1.20.5+, NOT NeoForge). Empirically-verified facts about THIS
port (do not assume otherwise):
- Item NBT is CompoundTag via ItemStack.getTag()/getOrCreateTag(). Data-component/stream-codec APIs
  are 1.20.5+ and DO NOT apply here.
- Creative tabs are already populated via CreativeModeTab.Builder.displayItems (works; verified).
- Registry objects have NO getRegistryName(); use ForgeRegistries.X.getKey(obj) / BuiltInRegistries.
- World rendering during RenderLevelStageEvent is CAMERA-RELATIVE: translate the PoseStack by
  -cameraPos before drawing world-space effects.
- Structures ARE registered in Java (StructureType) plus data-driven JSON/NBT; Java worldgen is not
  "ignored".
Return COMPLETE replacement files, each wrapped exactly as:
=== FILE: <repo-relative/path> ===
<full file content>
=== END FILE ===
"""

FILE_BLOCK_RE = re.compile(r"=== FILE:\s*(.+?)\s*===\n(.*?)\n=== END FILE ===", re.DOTALL)


def propose_fix(failure_ctx, files, screenshots):
    key = os.environ.get("ANTHROPIC_API_KEY")
    ctx_dump = HARNESS_OUT / "repair-context.txt"
    sources = {f: (REPO / f).read_text(encoding="utf-8", errors="replace") for f in files if (REPO / f).exists()}
    prompt = (
        f"{REALITY}\n\n[FAILING PLAYTEST RESULT]\n{failure_ctx}\n\n"
        f"[SCREENSHOTS]\n{chr(10).join(screenshots)}\n\n"
        + "\n\n".join(f"=== CURRENT FILE: {f} ===\n{src}" for f, src in sources.items())
        + "\n\n[TASK] Fix the defect so the playtest metric passes. Return only the changed files."
    )
    ctx_dump.write_text(prompt, encoding="utf-8")
    if not key:
        print(f"[orchestrator] no ANTHROPIC_API_KEY — wrote repair context to {ctx_dump} (no auto-fix).")
        return None
    try:
        import anthropic  # optional dependency
    except ImportError:
        print(f"[orchestrator] 'anthropic' not installed — wrote context to {ctx_dump} (no auto-fix).")
        return None
    print(f"[orchestrator] requesting fix from {MODEL} ...")
    client = anthropic.Anthropic(api_key=key)
    resp = client.messages.create(model=MODEL, max_tokens=8000,
                                  messages=[{"role": "user", "content": prompt}])
    text = "".join(block.text for block in resp.content if getattr(block, "type", "") == "text")
    edits = {path.strip(): body for path, body in FILE_BLOCK_RE.findall(text)}
    if not edits:
        print("[orchestrator] LLM returned no parseable FILE blocks; leaving code untouched.")
    return edits or None


# ── Gated repair loop ────────────────────────────────────────────────────────
def repair(scenario: Path, files, max_attempts):
    expectations = load_expectations(scenario)
    if not expectations:
        print(f"[orchestrator] no {scenario.stem}.expect.json — nothing to verify against."); return 2

    for attempt in range(1, max_attempts + 1):
        print(f"\n===== attempt {attempt}/{max_attempts} =====")
        result = run_scenario(scenario)
        failures = evaluate(result["metrics"], expectations)
        if not failures:
            print("[orchestrator] PASS — all expectations met."); return 0
        print("[orchestrator] failures:\n  " + "\n  ".join(failures))

        edits = propose_fix("\n".join(failures) + f"\nmetrics={result['metrics']}",
                            files, result["screenshots"])
        if not edits:
            print("[orchestrator] no automated fix available — stopping (context saved)."); return 1

        # Apply, then verify fail-closed: gate ladder must pass AND the scenario must now pass.
        touched = list(edits.keys())
        for path, body in edits.items():
            (REPO / path).write_text(body, encoding="utf-8")
            print(f"[orchestrator] applied change to {path}")
        gates_ok, _ = run_gates()
        if not gates_ok:
            print("[orchestrator] gate ladder FAILED on the proposed change — reverting.")
            git_revert(touched); continue
        recheck = run_scenario(scenario)
        if not evaluate(recheck["metrics"], expectations):
            print("[orchestrator] ACCEPTED — gates green and playtest now passes."); return 0
        print("[orchestrator] change passed gates but not the playtest — reverting.")
        git_revert(touched)

    print("[orchestrator] exhausted attempts without an accepted fix."); return 1


# ── GIF assembly ─────────────────────────────────────────────────────────────
def assemble_gif(clip):
    frames = sorted(SCREENSHOTS.glob(f"clip_{clip}_*.png"))
    if not frames:
        print(f"[orchestrator] no frames clip_{clip}_*.png in {SCREENSHOTS}"); return 1
    try:
        from PIL import Image
    except ImportError:
        print(f"[orchestrator] Pillow not installed; {len(frames)} frames are at {SCREENSHOTS}"); return 0
    imgs = [Image.open(f).convert("RGB") for f in frames]
    out = HARNESS_OUT / f"clip_{clip}.gif"
    imgs[0].save(out, save_all=True, append_images=imgs[1:], duration=100, loop=0)
    print(f"[orchestrator] wrote {out} ({len(frames)} frames)"); return 0


# ── CLI ──────────────────────────────────────────────────────────────────────
def _scenario_arg(name):
    p = Path(name)
    if not p.exists():
        p = PLAYTEST_DIR / "scenarios" / name
    return p


def main():
    ap = argparse.ArgumentParser(description="Astral Sorcery playtest orchestrator")
    sub = ap.add_subparsers(dest="cmd", required=True)
    for c in ("run", "check"):
        sp = sub.add_parser(c); sp.add_argument("scenario")
    rp = sub.add_parser("repair")
    rp.add_argument("scenario")
    rp.add_argument("--files", required=True, help="comma-separated repo-relative source files the fix may touch")
    rp.add_argument("--max-attempts", type=int, default=3)
    sub.add_parser("gates")
    gp = sub.add_parser("gif"); gp.add_argument("clip")
    args = ap.parse_args()

    if args.cmd == "run":
        r = run_scenario(_scenario_arg(args.scenario))
        print("\n[metrics] " + json.dumps(r["metrics"], indent=2))
        print("[screenshots] " + ", ".join(r["screenshots"]))
        return 0
    if args.cmd == "check":
        scenario = _scenario_arg(args.scenario)
        r = run_scenario(scenario)
        failures = evaluate(r["metrics"], load_expectations(scenario))
        print("\n[metrics] " + json.dumps(r["metrics"], indent=2))
        if failures:
            print("[CHECK FAILED]\n  " + "\n  ".join(failures)); return 1
        print("[CHECK PASSED]"); return 0
    if args.cmd == "gates":
        ok, _ = run_gates()
        print("[gates] " + ("PASS" if ok else "FAIL")); return 0 if ok else 1
    if args.cmd == "repair":
        return repair(_scenario_arg(args.scenario), [f.strip() for f in args.files.split(",")], args.max_attempts)
    if args.cmd == "gif":
        return assemble_gif(args.clip)
    return 0


if __name__ == "__main__":
    sys.exit(main())
