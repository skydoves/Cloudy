import json
import tempfile
import unittest
from pathlib import Path

from PIL import Image

import screenshot_changes as sc

SHA = "a" * 40
URL = "https://example.com/images"


def png(path, color, dot=None):
    path.parent.mkdir(parents=True, exist_ok=True)
    image = Image.new("RGB", (10, 10), color)
    if dot:
        image.putpixel((3, 3), dot)
    image.save(path)


class ScreenshotChangesTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.dir = Path(folder.name)

    def report(self):
        report = sc.compare(
            sc.device_captures(self.dir / "base"),
            sc.device_captures(self.dir / "pull"),
            self.dir / "out",
        )
        return report | {"base": SHA, "behind": 0}

    def render(self, report, succeeded=True):
        return sc.render(
            report and sc.checked(report),
            self.dir / "out/images",
            self.dir / "publish",
            URL,
            "https://example.com/run",
            succeeded,
        )

    def capture(self, side, api, case, color, dot=None):
        # AGP puts the captures into a folder named after the device, which has spaces in it.
        png(self.dir / side / f"emulator - {api}" / f"band_api{api}_{case}_actual.png", color, dot)

    def test_identical_captures_show_no_image(self):
        for side in ("base", "pull"):
            self.capture(side, 30, "blur", "blue")
        body = self.render(self.report())
        self.assertIn("No change in 1 screenshots", body)
        self.assertNotIn("<img", body)
        self.assertFalse((self.dir / "publish").exists())

    def test_only_the_changed_case_is_shown(self):
        for case in ("blur", "duotone"):
            self.capture("base", 30, case, "blue")
        self.capture("pull", 30, "blur", "blue")
        self.capture("pull", 30, "duotone", "blue", dot=(255, 0, 0))
        report = self.report()
        self.assertEqual(
            [{"group": "API 30", "case": "duotone", "state": "changed", "percent": 1.0}],
            report["cases"],
        )
        body = self.render(report)
        self.assertNotIn("blur", body)
        self.assertEqual(3, body.count("<img"))
        self.assertEqual(3, len(list((self.dir / "publish").iterdir())))

    def test_rounding_is_not_a_change(self):
        self.capture("base", 34, "blur", (100, 100, 100))
        self.capture("pull", 34, "blur", (102, 98, 100))
        self.assertEqual([], self.report()["cases"])
        self.capture("pull", 34, "blur", (103, 100, 100))
        self.assertEqual("changed", self.report()["cases"][0]["state"])

    def test_a_different_size_is_a_change(self):
        self.capture("base", 34, "blur", "blue")
        path = self.dir / "pull/band_api34_blur_actual.png"
        path.parent.mkdir(parents=True)
        Image.new("RGB", (12, 10), "blue").save(path)
        self.assertEqual(100.0, self.report()["cases"][0]["percent"])

    def test_new_and_missing_cases_are_named(self):
        self.capture("base", 30, "old", "blue")
        self.capture("pull", 30, "added", "blue")
        body = self.render(self.report())
        self.assertIn("**1 new, 1 missing** of 2", body)
        self.assertIn("#### New", body)
        self.assertIn("#### Missing", body)

    def test_expected_images_are_not_cases(self):
        png(self.dir / "pull/band_api30_blur_expected.png", "blue")
        self.assertEqual({}, sc.device_captures(self.dir / "pull"))

    def test_a_failed_reference_uses_what_the_run_drew(self):
        png(self.dir / "refs/smoke.png", "blue")
        png(self.dir / "refs/other.png", "blue")
        png(self.dir / "results/roborazzi/smoke_actual.png", "red")
        png(self.dir / "results/roborazzi/smoke_compare.png", "red")
        found = sc.host_captures(self.dir / "refs", self.dir / "results")
        self.assertEqual({("JVM", "smoke"), ("JVM", "other")}, found.keys())
        self.assertEqual("smoke_actual.png", found["JVM", "smoke"].name)

    def test_missing_report_and_failed_run_are_stated(self):
        body = self.render(None, succeeded=False)
        self.assertIn("did not succeed", body)
        self.assertIn("There is no comparison", body)

    def test_missing_base_is_stated(self):
        body = self.render({"base": None, "behind": 0, "unchanged": 0, "cases": []})
        self.assertIn("No finished run of `main`", body)

    def test_untrusted_fields_are_rejected(self):
        good = {"group": "API 30", "case": "blur", "state": "new"}
        report = {"base": SHA, "behind": 0, "unchanged": 0, "cases": [good]}
        sc.checked(report)
        for bad in (
            {"case": "../../secret"},
            {"case": "blur` | @someone"},
            {"case": "blur\n"},
            {"group": "API 30\n"},
            {"state": "other"},
            {"state": ["new"]},
            {"percent": "<img>"},
            {"percent": float("nan")},
        ):
            with self.subTest(bad), self.assertRaises(ValueError):
                sc.checked(report | {"cases": [good | bad]})
        for bad in ({"base": "main"}, {"behind": "1"}, {"unchanged": -1}, {"cases": None}):
            with self.subTest(bad), self.assertRaises(ValueError):
                sc.checked(report | bad)

    def test_a_file_that_is_not_a_png_is_not_published(self):
        self.capture("pull", 30, "blur", "blue")
        report = json.loads(json.dumps(self.report()))
        (self.dir / "out/images/api30-blur-pr.png").write_text("<script>")
        self.assertIn("not available", self.render(report))
        self.assertFalse((self.dir / "publish/api30-blur-pr.png").exists())

    def test_a_linked_image_folder_is_not_published(self):
        self.capture("pull", 30, "blur", "blue")
        report = json.loads(json.dumps(self.report()))
        (self.dir / "out/images").rename(self.dir / "elsewhere")
        (self.dir / "out/images").symlink_to(self.dir / "elsewhere")
        self.assertIn("not available", self.render(report))


if __name__ == "__main__":
    unittest.main()
