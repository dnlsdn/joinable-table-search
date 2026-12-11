"""Dependencies between the steps of PLAN.md, shared by briefing.py and inbox.py.

A step may always be **prepared** (code written and tested on data built in the tests), but it
may be **ticked** only when every step it needs is ticked on GitHub. The table mirrors
"Handoffs" in PLAN.md: change both together. Standard library only.
"""

import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# step -> steps that must be ticked before it can be finished (and ticked)
NEEDS = {
    "D1": [], "D2": [], "D3": ["D2", "G1"], "D4": ["D3", "G2"], "D5": ["G2"],
    "D6": ["D4", "D5"], "D7": ["D6", "G5", "F6"], "D8": ["G4"],
    "G1": ["D1"], "G2": ["G1", "D2"], "G3": ["G2"], "G4": ["G3"], "G5": ["G4"],
    "F1": ["D1"], "F2": ["F1"], "F3": ["G3"], "F4": ["F3"], "F5": ["F4"], "F6": ["F5"],
}
OWNER = {"D": "Daniel", "G": "Gioia", "F": "Fabio"}
PREFIX = {"daniel": "D", "fabio": "F", "gioia": "G"}


def plan_text() -> str:
    """PLAN.md as it is on GitHub (after `git fetch`), falling back to the local copy."""
    try:
        out = subprocess.run(["git", "show", "@{u}:PLAN.md"], cwd=ROOT, capture_output=True,
                             text=True, encoding="utf-8", timeout=10)
        if out.returncode == 0 and out.stdout:
            return out.stdout
    except Exception:
        pass
    return (ROOT / "PLAN.md").read_text(encoding="utf-8")


def ticked(plan: str) -> set[str]:
    return set(re.findall(r"^- \[x\] \*\*([DGF]\d+)\b", plan, re.M))


def next_step(plan: str, me: str) -> str | None:
    steps = re.findall(rf"^- \[ \] \*\*({PREFIX[me]}\d+)\b", plan, re.M)
    return steps[0] if steps else None


def status(me: str) -> tuple[str | None, list[str]]:
    """The user's next unticked step on GitHub and the steps it still waits for."""
    plan = plan_text()
    step = next_step(plan, me)
    if not step:
        return None, []
    done = ticked(plan)
    return step, [s for s in NEEDS.get(step, []) if s not in done]


def describe(step: str | None, missing: list[str]) -> str:
    if step is None:
        return "All your steps are ticked."
    if not missing:
        return (f"Next step {step}: UNBLOCKED, everything it needs is ticked on GitHub. Do it "
                "and finish it.")
    waits = ", ".join(f"{s} ({OWNER[s[0]]})" for s in missing)
    return (f"Next step {step}: WAITS FOR {waits}, not ticked on GitHub yet. You may prepare it "
            "(code and tests on data built in the tests, as the brief says) but NOT tick it, and "
            "never invent or imitate the missing part. If there is nothing left to prepare, do "
            "what the brief says to do meanwhile, or tell your user it is blocked and stop.")
