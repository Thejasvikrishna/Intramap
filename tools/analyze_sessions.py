#!/usr/bin/env python3
"""Offline report for IntraMap research sessions.

Usage: python tools/analyze_sessions.py SESSION.jsonl [SESSION2.jsonl ...] [--out report]

Reads the session logs exported from the app (Tools > Export research files) and writes:
  <out>_summary.csv   one row per ground-truth mark
  <out>_report.png    error distribution, error per mark, and estimate spread over time
and prints a text summary. Ground truth comes only from the marks you made in the app.
"""
import argparse, csv, json, math, re, statistics, sys


def load(path):
    events = []
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            line = line.strip()
            if not line:
                continue
            try:
                events.append(json.loads(line))
            except json.JSONDecodeError:
                continue
    return events


def marks(events, session):
    rows = []
    for e in events:
        if e.get("type") != "ground_truth":
            continue
        try:
            x, y, ex, ey = (float(e[k]) for k in ("x", "y", "estX", "estY"))
        except (KeyError, TypeError, ValueError):
            continue
        same = e.get("floor") == e.get("estFloor")
        rows.append({
            "session": session, "t_s": float(e.get("t", 0)) / 1000.0, "place": e.get("place", ""),
            "same_floor": same, "error_m": math.hypot(x - ex, y - ey) if same else None,
            "spread_m": e.get("spread"),
        })
    return rows


def percentile(sorted_values, p):
    rank = max(1, min(len(sorted_values), math.ceil(p * len(sorted_values))))
    return sorted_values[rank - 1]


SCAN_ACCEPTED = re.compile(r"^Camera observation accepted: (.*?)\. Fixed ")


def ambiguity_outcomes(events):
    """For each ambiguity event, find the next accepted scan and compare estimate spread before and after it."""
    estimates = [(float(e["t"]), float(e["spread"])) for e in events
                 if e.get("type") == "estimate" and isinstance(e.get("spread"), (int, float)) and "t" in e]
    scans = []
    for e in events:
        match = SCAN_ACCEPTED.match(str(e.get("text", ""))) if e.get("type") == "status" and "t" in e else None
        if match:
            scans.append((float(e["t"]), match.group(1).strip()))
    results = []
    for e in events:
        if e.get("type") != "ambiguity" or "t" not in e:
            continue
        t0 = float(e["t"])
        hit = next(((t, name) for t, name in scans if t >= t0), None)
        next_scan = hit[0] if hit else None
        scanned = hit[1] if hit else None
        before = [sp for t, sp in estimates if t <= t0]
        after = [sp for t, sp in estimates if next_scan is not None and next_scan < t <= next_scan + 10000]
        results.append({
            "t_s": t0 / 1000.0, "hypotheses": e.get("hypotheses"), "suggested": e.get("suggested"),
            "gain_bits": e.get("gainBits"), "scan_followed": next_scan is not None,
            "scanned": scanned,
            "took_suggestion": bool(scanned and e.get("suggested") and scanned.lower() == str(e["suggested"]).lower()),
            "spread_before": before[-1] if before else None, "spread_after": after[0] if after else None,
        })
    return results


def summarize(rows, events_by_session):
    out = []
    errors = sorted(r["error_m"] for r in rows if r["error_m"] is not None)
    out.append(f"Sessions: {len(events_by_session)}")
    out.append(f"Ground-truth marks: {len(rows)}")
    if rows:
        out.append(f"Correct floor: {100 * sum(r['same_floor'] for r in rows) / len(rows):.0f}%")
    if errors:
        out.append(f"Error (same-floor marks, n={len(errors)}): mean {statistics.mean(errors):.2f} m, "
                   f"median {statistics.median(errors):.2f} m, 95th percentile {percentile(errors, 0.95):.2f} m")
        for limit in (1, 2, 3):
            out.append(f"  within {limit} m: {100 * sum(e <= limit for e in errors) / len(errors):.0f}%")
    step_ms = [float(e["ms"]) for evs in events_by_session.values() for e in evs
               if e.get("type") == "step" and "ms" in e]
    if step_ms:
        out.append(f"Step processing: mean {statistics.mean(step_ms):.2f} ms, max {max(step_ms):.2f} ms (n={len(step_ms)})")
    for name, evs in events_by_session.items():
        battery = [e["percent"] for e in evs if e.get("type") == "battery" and isinstance(e.get("percent"), (int, float))]
        if len(battery) >= 2:
            out.append(f"{name}: battery {battery[0]}% to {battery[-1]}%")
    amb = [r for evs in events_by_session.values() for r in ambiguity_outcomes(evs)]
    if amb:
        followed = [r for r in amb if r["scan_followed"]]
        improved = [r for r in followed if r["spread_before"] is not None and r["spread_after"] is not None
                    and r["spread_after"] < r["spread_before"]]
        measurable = [r for r in followed if r["spread_before"] is not None and r["spread_after"] is not None]
        out.append(f"Ambiguity events: {len(amb)}; followed by an accepted scan: {len(followed)}; "
                   f"spread dropped after the scan: {len(improved)} of {len(measurable)} measurable")
        took = [r for r in followed if r["took_suggestion"]]
        out.append(f"Scans that matched the suggested sign: {len(took)} of {len(followed)}")
    return "\n".join(out), errors


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("files", nargs="+")
    parser.add_argument("--out", default="research")
    args = parser.parse_args()

    events_by_session, rows = {}, []
    for path in args.files:
        events = load(path)
        events_by_session[path] = events
        rows.extend(marks(events, path))

    text, errors = summarize(rows, events_by_session)
    print(text)

    with open(f"{args.out}_summary.csv", "w", newline="", encoding="utf-8") as handle:
        writer = csv.DictWriter(handle, fieldnames=["session", "t_s", "place", "same_floor", "error_m", "spread_m"])
        writer.writeheader()
        writer.writerows(rows)

    if not errors:
        print("No same-floor ground-truth marks, so no chart was written.")
        return 0

    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt

    fig, (left, right, bottom) = plt.subplots(1, 3, figsize=(16, 4))
    share = [(i + 1) / len(errors) for i in range(len(errors))]
    left.step(errors, share, where="post")
    left.set_xlabel("Position error (m)")
    left.set_ylabel("Share of marks at or below")
    left.set_title(f"Error distribution (n={len(errors)})")
    left.grid(alpha=0.3)

    timed = [r for r in rows if r["error_m"] is not None]
    right.scatter([r["t_s"] for r in timed], [r["error_m"] for r in timed])
    right.set_xlabel("Time into session (s)")
    right.set_ylabel("Position error (m)")
    right.set_title("Error at each ground-truth mark")
    right.grid(alpha=0.3)

    for name, evs in events_by_session.items():
        pts = [(float(e["t"]) / 1000.0, float(e["spread"])) for e in evs
               if e.get("type") == "estimate" and isinstance(e.get("spread"), (int, float)) and "t" in e]
        if pts:
            bottom.plot([p[0] for p in pts], [p[1] for p in pts], label=name.split("/")[-1])
        for e in evs:
            text = str(e.get("text", "")) if e.get("type") == "status" else ""
            if text.startswith("Camera observation accepted"):
                bottom.axvline(float(e["t"]) / 1000.0, color="green", alpha=0.4)
            elif text.startswith("Rejected"):
                bottom.axvline(float(e["t"]) / 1000.0, color="red", alpha=0.4)
    bottom.set_xlabel("Time into session (s)")
    bottom.set_ylabel("Estimate spread (m)")
    bottom.set_title("Estimate spread (green: scan accepted, red: rejected)")
    bottom.grid(alpha=0.3)
    if bottom.get_legend_handles_labels()[0]:
        bottom.legend(fontsize=7)
    fig.tight_layout()
    fig.savefig(f"{args.out}_report.png", dpi=150)
    return 0


if __name__ == "__main__":
    sys.exit(main())
