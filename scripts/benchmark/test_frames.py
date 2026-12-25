import unittest

from frames import collect_stages, summarize


class FrameReportTest(unittest.TestCase):
    def test_sampling_same_frame_twice_merges_completed_stages(self):
        data = {}
        header = ("Flags,FrameTimelineVsyncId,HandleInputStart,SyncQueued,IssueDrawCommandsStart,"
                  "SwapBuffers,CommandSubmissionCompleted,GpuCompleted,\n")
        collect_stages(header + "0,71,1,2000001,2,3000002,9,9223372036854775807,\n", data)
        self.assertNotIn("gpu_ms", data[71])
        collect_stages(header + "0,71,1,2000001,2,3000002,9,5000009,\n", data)
        self.assertEqual(data, {71: {"ui_ms": 2, "issue_ms": 3, "gpu_ms": 5}})

    def test_overlapping_actions_and_idle_do_not_inflate_gaps(self):
        actions = [{"ms": t, "window_ms": 520} for t in (0, 100, 2000)]
        frames = [dict(start_ms=t, display_ms=t + 9, duration_ms=18, jank="None", present="On-time Present")
                  for t in (70, 90, 110, 120, 850, 2020, 2040)]
        frames[2].update(jank="App Deadline Missed, Buffer Stuffing", present="Dropped Frame")
        result = summarize(frames, actions)
        self.assertEqual([a["frames"] for a in actions], [2, 2, 2])
        self.assertEqual(result["frames"], 6)
        self.assertEqual(result["display_gap_max_ms"], 30)
        self.assertEqual(result["app_deadline_misses"], 1)
        self.assertEqual(result["dropped"], 1)

    def test_missing_app_data_fails_the_run(self):
        with self.assertRaises(ValueError):
            summarize([], [{"ms": 0, "window_ms": 520}])

    def test_action_counts_presents_separately_from_frames_started(self):
        frames = [dict(start_ms=t, display_ms=t + 25, duration_ms=15, jank="None", present="On-time Present")
                  for t in (90, 100, 150, 400, 590)]
        frames[3]["present"] = "Dropped Frame"
        action = {"ms": 100, "window_ms": 500}
        summarize(frames, [action])
        self.assertEqual(action["frames"], 4)
        self.assertEqual(action["displayed"], 3)
        self.assertEqual(action["longest_gap_ms"], 50)
        self.assertEqual(action["gap_start_ms"], 25)
