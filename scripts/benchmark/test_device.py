import subprocess
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import Mock, patch

from PIL import Image

from run import Device, FOCUS, record


class DeviceSafetyTest(unittest.TestCase):
    def test_foreground_guard_rejects_background_main_activity(self):
        # Replay dumpsys output locally. Do not contact the phone, even on failure.
        guard = FOCUS.replace("dumpsys window displays", "cat")
        target = "Window{123 u0 com.squartor.reader/com.squartor.reader.MainActivity}"
        for window, expected in [(target, 0), ("Window{456 u0 other/app}", 1), ("null", 1)]:
            result = subprocess.run(["sh", "-c", guard], text=True,
                                    input=f"mCurrentFocus={window}\notherWindow={target}\n")
            self.assertEqual(result.returncode, expected)

    def test_cover_moves_and_duplicate_fails_closed(self):
        device = Device.__new__(Device)
        device.refs = Path(".")
        device.checks = []
        grid = Image.new("RGB", (360, 800))
        cover = Image.new("RGB", (103, 143), "red")
        grid.paste(cover, (128, 348))
        with patch.object(device, "snapshot", return_value=grid), patch("run.preview", return_value=cover):
            device.check("shelf", "start")
            self.assertEqual(device.book[:2], (128, 348))
            grid.paste(cover, (242, 536))
            with self.assertRaises(ValueError):
                device.check("shelf", "start")

    def test_interrupt_does_not_send_cleanup_commands(self):
        device = Mock(adb=["adb", "-t", "123"])
        device.run.side_effect = KeyboardInterrupt
        with patch("run.subprocess.Popen") as popen, patch("run.time.sleep"), patch("builtins.print"):
            popen.return_value.stdout.readline.return_value = "123"
            popen.return_value.poll.return_value = None
            with self.assertRaises(KeyboardInterrupt):
                record(device, SimpleNamespace(), 3)
        self.assertEqual(popen.call_count, 2)
        device.shell.assert_not_called()

    def test_switch_stops_before_final_back_if_second_tap_did_not_open_book(self):
        for scene, expected in [("switch", "detail"), ("reverse", "reader")]:
            device = Mock()
            device.check.side_effect = [None, ValueError("missed tap")]
            with patch("run.time.sleep"), self.assertRaisesRegex(ValueError, "missed tap"):
                Device.run(device, SimpleNamespace(scene=scene, from_list=True, reopen_ms=250))
            self.assertEqual(device.check.call_args.args, (expected, "second"))
            self.assertEqual(device.act.call_count, 1)
            self.assertEqual(device.burst.call_args.args[0][1][1], expected)
