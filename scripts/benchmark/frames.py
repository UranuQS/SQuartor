"""Summarize only the reader's main surface, excluding idle gaps between actions."""

import json
import math
from pathlib import Path
from statistics import median


FRAMES = """
SELECT app.ts / 1e6 AS start_ms, app.dur / 1e6 AS duration_ms,
       app.surface_frame_token AS token, app.jank_type AS jank,
       app.present_type AS present, (sf.ts + sf.dur) / 1e6 AS display_ms
FROM actual_frame_timeline_slice AS app
JOIN process p ON p.upid = app.upid
LEFT JOIN actual_frame_timeline_slice AS sf
  ON sf.display_frame_token = app.display_frame_token
 AND sf.layer_name IS NULL AND sf.dur > 0
WHERE p.name = 'com.squartor.reader'
  AND app.layer_name LIKE '%com.squartor.reader/com.squartor.reader.MainActivity#%'
  AND app.dur > 0
ORDER BY app.ts
"""


def percentile(values, fraction):
    return round(sorted(values)[math.ceil(len(values) * fraction) - 1], 2) if values else None


def collect_stages(text, samples):
    """Join by frame ID, since gfxinfo and Perfetto use different clocks after sleep."""
    headers = []
    for line in text.splitlines():
        if line.startswith("Flags,"):
            headers = line.rstrip(",").split(",")
        elif headers and line.startswith("0,"):
            row = dict(zip(headers, map(int, line.rstrip(",").split(","))))
            stages = {}
            for label, begin, end in [
                ("ui_ms", "HandleInputStart", "SyncQueued"),
                ("issue_ms", "IssueDrawCommandsStart", "SwapBuffers"),
                ("gpu_ms", "CommandSubmissionCompleted", "GpuCompleted"),
            ]:
                a, b = row.get(begin, 0), row.get(end, 0)
                if 0 < a <= b and b - a < 5_000_000_000:
                    stages[label] = round((b - a) / 1e6, 3)
            if stages and "FrameTimelineVsyncId" in row:
                samples.setdefault(row["FrameTimelineVsyncId"], {}).update(stages)


def stage_stats(frames):
    result = {}
    for key in ("ui_ms", "issue_ms", "gpu_ms"):
        values = [f[key] for f in frames if key in f]
        if values:
            result[key] = {"count": len(values), "p95": percentile(values, 0.95),
                           "max": percentile(values, 1)}
    return result


def summarize(frames, actions):
    # A frame belongs to at most one action. /proc/uptime has 10 ms resolution.
    active, bursts = [], []
    times = sorted({f["display_ms"] for f in frames if f["display_ms"] and f["present"] != "Dropped Frame"})
    for index, action in enumerate(actions):
        start = action["ms"]
        end = start + action["window_ms"]
        if index + 1 < len(actions):
            end = min(end, actions[index + 1]["ms"])
        batch = [f for f in frames if start <= f["start_ms"] < end]
        action["frames"] = len(batch)
        # Frame production and presentation straddle action boundaries. Count actual
        # presents by display time, including a frame submitted just before the input.
        presented = [t for t in times if start <= t < end]
        pauses = [(b - a, a - start) for a, b in zip(presented, presented[1:])]
        action["displayed"] = len(presented)
        if pauses:
            gap, offset = max(pauses)
            action["longest_gap_ms"] = round(gap, 2)
            action["gap_start_ms"] = round(offset, 2)
        action["p95_ms"] = percentile([f["duration_ms"] for f in batch], 0.95)
        action["max_ms"] = percentile([f["duration_ms"] for f in batch], 1)
        action["stages"] = stage_stats(batch)
        active.extend(batch)
        if not bursts or bursts[-1][1] < start:
            bursts.append([start, end])
        else:
            bursts[-1][1] = end
    if not active:
        raise ValueError("No app frames in the action windows. Check the trace and device clock.")
    durations = [f["duration_ms"] for f in active]
    # Present intervals use actual SurfaceFlinger times. Do not bridge two unrelated animations.
    gaps = [b - a for a, b in zip(times, times[1:])
            if any(start <= a < b < end for start, end in bursts)]
    return {
        "frames": len(active),
        "stages": stage_stats(active),
        "app_p95_ms": percentile(durations, 0.95),
        "app_p99_ms": percentile(durations, 0.99),
        "app_max_ms": percentile(durations, 1),
        "app_deadline_misses": sum("App Deadline Missed" in (f["jank"] or "") for f in active),
        "dropped": sum(f["present"] == "Dropped Frame" for f in active),
        "display_gap_p95_ms": percentile(gaps, 0.95),
        "display_gap_max_ms": percentile(gaps, 1),
        "display_gaps_over_33ms": sum(g > 33.33 for g in gaps),
    }


def analyze(folder: Path, metadata, samples):
    from perfetto.trace_processor import TraceProcessor

    with TraceProcessor(trace=str(folder / "frames.trace")) as processor:
        lost = list(processor.query("SELECT name FROM stats WHERE severity='data_loss' AND value > 0"))
        if lost:
            raise ValueError(f"Trace data loss: {lost}")
        frames = [vars(row) for row in processor.query(FRAMES)]
    for frame in frames:
        frame.update(samples.get(frame["token"], {}))
    (folder / "frames.json").write_text(json.dumps(frames, indent=2))
    report = summarize(frames, metadata["actions"])
    (folder / "report.json").write_text(json.dumps({**metadata, **report}, indent=2))
    return report


def compare(folders):
    """Read only successful reports. Each run has equal weight irrespective of its frame count."""
    groups = {}
    for path in folders:
        report = json.loads((Path(path) / "report.json").read_text())
        if report["status"] != "review_video":
            raise ValueError(f"Incomplete run: {path}")
        key = (report["model"], report["scene"], report["pace"], report["apk_sha256"][:12],
               "list" if report.get("from_list") else "default")
        groups.setdefault(key, []).append(report)
    for key, runs in groups.items():
        print(*key, f"runs={len(runs)}")
        if key[1] == "open":
            for name in ("open", "close"):
                steps = [a for r in runs for a in r["actions"] if a["action"] == name]
                if not steps or any("longest_gap_ms" not in a for a in steps):
                    raise ValueError(f"Missing display data for {name}")
                print(f"  {name} n={len(steps)} median displayed={median(a['displayed'] for a in steps)}"
                      f" longest gap median={median(a['longest_gap_ms'] for a in steps):.2f} ms"
                      f" max={max(a['longest_gap_ms'] for a in steps):.2f} ms")
        for metric in ("app_p95_ms", "app_p99_ms", "display_gap_p95_ms",
                       "display_gap_max_ms", "display_gaps_over_33ms"):
            values = [r[metric] for r in runs if r[metric] is not None]
            if values:
                print(f"  {metric} median={median(values):.2f} range={min(values)}..{max(values)}")
        for stage in ("ui_ms", "issue_ms", "gpu_ms"):
            valid = [r["stages"][stage] for r in runs
                     if r.get("stages", {}).get(stage, {}).get("count", 0) >= 0.95 * r["frames"]]
            if valid:
                print(f"  {stage} median p95={median(s['p95'] for s in valid):.2f}"
                      f" peak={max(s['max'] for s in valid):.2f} coverage={len(valid)}/{len(runs)} runs")


if __name__ == "__main__":
    import argparse

    parser = argparse.ArgumentParser(description="Compare reviewed runs without accessing a device")
    parser.add_argument("folders", nargs="+")
    compare(parser.parse_args().folders)
