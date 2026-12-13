import unittest

from discord_rpc_companion import build_activity


class BuildActivityTests(unittest.TestCase):
    def test_playing_uses_listening_status_and_progress_timestamps(self):
        activity = build_activity(
            {
                "event": "playing",
                "enabled": True,
                "title": "Obsessed",
                "artist": "Mariah Carey",
                "album": "Memoirs",
                "duration_ms": 242_000,
                "position_ms": 53_000,
                "status_line": "artist",
                "show_progress": True,
                "show_artwork": True,
                "show_artist_badge": True,
            },
            now_ms=1_000_000,
            large_image_key="lucid",
            small_image_key="artist",
        )

        self.assertEqual(activity["activity_type"], 2)
        self.assertEqual(activity["status_display_type"], 1)
        self.assertEqual(activity["state"], "Mariah Carey")
        self.assertEqual(activity["details"], "Obsessed")
        self.assertEqual(activity["start"], 947_000)
        self.assertEqual(activity["end"], 1_189_000)
        self.assertEqual(activity["large_image"], "lucid")
        self.assertEqual(activity["small_image"], "artist")

    def test_paused_activity_has_no_playback_timeline(self):
        activity = build_activity(
            {
                "event": "paused",
                "enabled": True,
                "show_when_paused": True,
                "title": "Obsessed",
                "artist": "Mariah Carey",
                "status_line": "artist",
                "show_progress": True,
            }
        )

        self.assertEqual(activity["state"], "Paused · Mariah Carey")
        self.assertNotIn("start", activity)
        self.assertNotIn("end", activity)

    def test_stopped_or_hidden_paused_activity_clears(self):
        self.assertIsNone(build_activity({"event": "stopped"}))
        self.assertIsNone(
            build_activity(
                {
                    "event": "paused",
                    "enabled": True,
                    "show_when_paused": False,
                    "title": "Obsessed",
                }
            )
        )

    def test_text_is_normalized_and_bounded(self):
        activity = build_activity(
            {
                "event": "playing",
                "enabled": True,
                "title": "  A\n" + ("x" * 140),
                "artist": " Artist ",
                "status_line": "title",
            }
        )
        self.assertEqual(len(activity["details"]), 128)
        self.assertEqual(activity["state"], "Artist")

    def test_album_status_falls_back_to_artist_when_album_is_missing(self):
        activity = build_activity(
            {
                "event": "playing",
                "enabled": True,
                "title": "Track",
                "artist": "Artist",
                "album": "",
                "status_line": "album",
            }
        )
        self.assertEqual(activity["state"], "Artist")


if __name__ == "__main__":
    unittest.main()
