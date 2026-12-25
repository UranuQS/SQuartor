# /// script
# requires-python = ">=3.10"
# dependencies = ["perfetto==0.60.0", "pillow>=10"]
# ///
"""On-device benchmark. See docs/PERFORMANCE.md for consent and scene calibration."""

import argparse
import json
import math
import subprocess
import threading
import time
import uuid
from pathlib import Path

from PIL import Image, ImageChops, ImageStat

from frames import analyze, collect_stages


ROOT = Path(__file__).resolve().parents[2]
FOCUS = ("dumpsys window displays | grep 'mCurrentFocus=' | "
         "grep -F ' com.squartor.reader/com.squartor.reader.MainActivity}' >/dev/null")
CLOCK = "read now rest < /proc/uptime; echo $now"
TRACE = """
buffers: { size_kb: 16384 fill_policy: RING_BUFFER }
data_sources: { config { name: "android.surfaceflinger.frametimeline" } }
data_sources: { config { name: "linux.process_stats" process_stats_config { scan_all_processes_on_start: true } } }
"""
# Regions in a 360 x 800 preview. Avoid clocks, FPS readout and animated backgrounds.
REGIONS = {
    "home": (25, 268, 330, 420),
    "recent": (17, 508, 115, 642),
    "list": (17, 367, 109, 687),
    "controls": (15, 668, 345, 780),
    "detail": (18, 180, 340, 411),
    "reader": (25, 180, 335, 640),
}
INTERVALS = {"normal": 900, "fast": 350, "burst": 180, "extreme": 125}


def preview(path):
    with Image.open(path) as image:
        return image.convert("RGB").resize((360, 800))


class Device:
    def __init__(self, args, folder):
        self.adb = ["adb", "-t", str(args.transport)]
        self.folder = folder
        self.refs = args.refs
        self.actions = []
        self.checks = []
        self.samples = {}
        model = self.shell("getprop ro.product.model")
        if model != args.model:
            raise ValueError(f"Wrong model: {model}")
        display = self.shell("dumpsys window displays")
        if args.scene != "manual" and "450dpi" not in display:
            raise ValueError("Only calibrated for 450 dpi. Use manual capture.")
        if args.scene != "manual" and "cur=1080x2400" not in display:
            raise ValueError("Only calibrated for 1080x2400 portrait. Use manual capture.")
        self.shell(FOCUS)

    def shell(self, command):
        return subprocess.check_output(self.adb + ["shell", command], text=True, timeout=8).strip()

    def sample_stages(self, stop):
        # Read the rolling window without resetting any app counters.
        while not stop.wait(0.32):
            try:
                collect_stages(self.shell("dumpsys gfxinfo com.squartor.reader framestats"), self.samples)
            except (ValueError, subprocess.SubprocessError) as error:
                print(f"Partial gfxinfo coverage: {error}")
                break

    def snapshot(self, name):
        self.shell(FOCUS)
        path = self.folder / f"{name}.png"
        path.write_bytes(subprocess.check_output(self.adb + ["exec-out", "screencap", "-p"], timeout=10))
        self.shell(FOCUS)
        return preview(path)

    def check(self, scene, label):
        actual = self.snapshot(label)
        expected = preview(self.refs / f"{scene}.png")
        if scene == "shelf":
            # Locate a locally verified crop of the cover. Reading a book can change the order.
            candidates = []
            for top in (348, 536):
                for left in (15, 128, 242):
                    box = (left, top, left + 103, top + 143)
                    delta = ImageChops.difference(actual.crop(box), expected.resize((103, 143)))
                    candidates.append((sum(ImageStat.Stat(delta).mean) / 3, box))
            error, self.book = min(candidates)
            if error > 13 or sorted(candidates)[1][0] < error + 6:
                raise ValueError("Cannot uniquely locate the calibrated cover in this grid")
            self.checks.append({"check": label, "book": self.book, "error": round(error, 2)})
            return actual
        delta = ImageChops.difference(actual, expected).crop(REGIONS[scene])
        error = round(sum(ImageStat.Stat(delta).mean) / 3, 2)
        self.checks.append({"check": label, "reference": scene, "error": error})
        if error > 13:
            raise ValueError(f"Screen changed at {label} (error {error}). Stop and check the image.")
        return actual

    def act(self, label, command="", window=520):
        # Check foreground in the same shell invocation as each individual input.
        result = self.shell(f"{FOCUS} || exit 42\n{CLOCK}\n" + (f"cmd input {command}" if command else ""))
        stamp = round(float(result) * 1000)
        self.actions.append({"action": label, "ms": stamp, "window_ms": window})

    def burst(self, events):
        start = time.monotonic()
        for offset, label, command in events:
            time.sleep(max(0, start + offset / 1000 - time.monotonic()))
            self.act(label, command)

    def run(self, args):
        if args.scene == "manual":
            self.act("manual", window=args.seconds * 1000)
            stop = time.monotonic() + args.seconds
            while time.monotonic() < stop:
                time.sleep(0.4)
                self.shell(FOCUS)
        elif args.scene == "open":
            # Single deliberate taps, with no reversal. Verify both screens only after settling.
            origin = "list" if args.from_list else "recent"
            for i in range(4):
                if i:
                    self.check(origin, f"{origin}-{i}")
                self.act("open", "tap 185 1850" if args.from_list else "tap 185 1725")
                time.sleep(0.85)
                self.check("detail", f"detail-{i}")
                self.act("close", "tap 107 187")
                time.sleep(0.85)
        elif args.scene in ("switch", "reverse"):
            # Verify both destinations. A missed tap must never lead to Back on the home page.
            if not args.from_list:
                self.check("recent", "next-book")
            local = ("reader", "tap 185 1280" if args.from_list else "tap 730 1200")
            online = ("detail", "tap 185 1850" if args.from_list else "tap 185 1725")
            first, second = (local, online) if args.scene == "switch" else (online, local)
            self.act(*first)
            time.sleep(0.85)
            self.check(first[0], "first")
            self.burst([(0, "back", "keyevent 4"), (args.reopen_ms, *second)])
            time.sleep(0.85)
            self.check(second[0], "second")
            self.act("close", "tap 107 187" if second == online else "keyevent 4")
        elif args.scene == "tabs":
            step = INTERVALS[args.pace]
            self.burst([(i * step, "home" if i % 2 else "shelf",
                         "tap 165 2253" if i % 2 else "tap 355 2253")
                        for i in range(12)])
        elif args.scene == "sheets":
            self.burst([(0, "illustrations", "tap 703 190"), (930, "close-images", "keyevent 4"),
                        (1750, "contents", "tap 122 2103"), (2500, "close-contents", "keyevent 4"),
                        (3300, "settings", "tap 960 2103"), (4050, "close-settings", "keyevent 4")])
        elif args.scene == "detail":
            # Interrupt opening before the book settles, then interrupt the closing animation too.
            tap = f"tap {(self.book[0] + 51) * 3} {(self.book[1] + 71) * 3}"
            self.burst([(0, "open", tap), (390, "back", "keyevent 4"),
                        (390 + args.reopen_ms, "reopen", tap)])
            time.sleep(0.75)
            self.check("detail", "reopened")
            self.act("continue", "tap 742 1170")
            time.sleep(1)
            self.check("reader", "reading")
            self.burst([(0, "reader-back", "keyevent 4"), (230, "detail-back", "keyevent 4"),
                        (750, "home", "tap 165 2253")])
        else:
            self.act("continue", "tap 730 1200")
            time.sleep(1.1)
            self.check("reader", "reading")
            self.act("reader-back", "keyevent 4")
        time.sleep(0.85)
        self.shell(FOCUS)


def record(device, args, seconds):
    name = "squartor-" + uuid.uuid4().hex
    video = f"/data/local/tmp/{name}.mp4"
    trace = f"/data/misc/perfetto-traces/{name}.trace"
    config = TRACE + f"duration_ms: {seconds * 1000}\n"
    tracer = subprocess.Popen(device.adb + ["shell", "perfetto", "--txt", "-c", "-", "-o", trace],
                              stdin=subprocess.PIPE, text=True)
    tracer.stdin.write(config)
    tracer.stdin.close()
    recorder = subprocess.Popen(device.adb + ["shell", f"echo $$; exec screenrecord --time-limit {seconds} {video}"],
                                stdout=subprocess.PIPE, text=True)
    pid = recorder.stdout.readline().strip()
    stop = threading.Event()
    sampler = threading.Thread(target=device.sample_stages, args=(stop,), daemon=True)
    sampler.start()
    interrupted = False
    try:
        time.sleep(0.7)
        if not pid.isdecimal() or recorder.poll() is not None or tracer.poll() is not None:
            raise RuntimeError("Recording or trace failed to start")
        device.run(args)
        if recorder.poll() is not None or tracer.poll() is not None:
            raise RuntimeError("Capture ended early, discard this run")
    except KeyboardInterrupt:
        # The user may have reclaimed the device. Do not start any more adb commands.
        interrupted = True
        stop.set()
        recorder.terminate()
        tracer.terminate()
        print(f"Interrupted. Check {video} and {trace} only after control is authorized again.")
        raise
    finally:
        stop.set()
        sampler.join(timeout=3)
        if not interrupted:
            if recorder.poll() is None and pid.isdecimal():
                device.shell(f"if grep -aqF '{video}' /proc/{pid}/cmdline; then kill -2 {pid}; fi")
            recorder.wait(timeout=10)
            tracer.wait(timeout=seconds + 8)
            for remote, local in ((video, "screen.mp4"), (trace, "frames.trace")):
                subprocess.run(device.adb + ["pull", remote, str(device.folder / local)], check=True, timeout=45)
                device.shell(f"rm {remote}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--control", required=True, action="store_true", help="Current user authorized device control")
    parser.add_argument("--transport", type=int, required=True)
    parser.add_argument("--model", default="MEIZU 20")
    parser.add_argument("--scene", required=True, choices=["tabs", "open", "switch", "reverse", "detail", "read", "sheets", "manual"])
    parser.add_argument("--refs", type=Path, help="Locally verified PNG references, required for scripted input")
    parser.add_argument("--pace", choices=INTERVALS, default="burst", help="Tabs only")
    parser.add_argument("--from-list", action="store_true", help="Open/switch from shelf list, second row")
    parser.add_argument("--seconds", type=int, default=15, help="Manual only, 2..90")
    parser.add_argument("--reopen-ms", type=int, default=360, help="Detail or switch, 120..900")
    args = parser.parse_args()
    if args.from_list and args.scene not in ("open", "switch", "reverse"):
        parser.error("--from-list requires open, switch or reverse")
    if not 2 <= args.seconds <= 90 or not 120 <= args.reopen_ms <= 900:
        parser.error("Invalid duration")
    refs = {"detail": ["shelf", "detail", "reader", "home"], "read": ["home", "reader"],
            "open": ["recent", "detail", "home"],
            "switch": ["home", "recent", "detail"], "reverse": ["home", "recent", "detail"],
            "tabs": ["home"], "sheets": ["controls"], "manual": []}[args.scene]
    if args.from_list:
        refs = ["list", "detail"]
    if args.scene in ("switch", "reverse"):
        refs.append("reader")
    for scene in refs:
        if not args.refs or not (args.refs / f"{scene}.png").is_file():
            parser.error(f"Missing --refs directory containing {scene}.png")
    folder = ROOT / "artifacts" / "benchmark" / (time.strftime("%Y%m%d-%H%M%S-") + args.scene)
    folder.mkdir(parents=True)
    print(folder, flush=True)
    device = Device(args, folder)
    if refs:
        device.check(refs[0], "start")
    metadata = {"model": args.model, "scene": args.scene, "pace": args.pace if args.scene == "tabs" else None,
                "from_list": args.from_list,
                "actions": device.actions, "checks": device.checks, "status": "incomplete",
                "apk_sha256": device.shell('sha256sum "$(pm path com.squartor.reader | head -1 | cut -d: -f2)"').split()[0],
                "battery_temp_deci_c": device.shell("dumpsys battery | grep temperature").split()[-1]}
    try:
        duration = {"manual": args.seconds + 4, "tabs": math.ceil(11 * INTERVALS[args.pace] / 1000) + 5,
                    "open": 23, "switch": 10, "reverse": 10, "detail": 11, "read": 8, "sheets": 8}[args.scene]
        record(device, args, duration)
        if refs:
            end_scene = "controls" if args.scene == "sheets" else "list" if args.from_list else "home"
            end = device.check(end_scene, "end")
            if args.scene == "detail":
                # A stale cover at its previous grid position can survive over a normal home card.
                old = preview(args.refs / "shelf.png").resize((103, 143))
                error = ImageStat.Stat(ImageChops.difference(old, end.crop(device.book))).mean
                metadata["old_cover_error"] = round(sum(error) / 3, 2)
                if metadata["old_cover_error"] < 18:
                    raise ValueError("Old book cover remains above home. Check end.png.")
        metadata["status"] = "review_video"
    finally:
        (folder / "run.json").write_text(json.dumps(metadata, indent=2))
    print(analyze(folder, metadata, device.samples))
    print("Actual intervals (ms):", [b["ms"] - a["ms"] for a, b in zip(device.actions, device.actions[1:])])


if __name__ == "__main__":
    main()
