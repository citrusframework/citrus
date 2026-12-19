import importlib.util
import json
import os
import subprocess
import sys
import tempfile
import unittest

SCRIPT = os.path.normpath(os.path.join(os.path.dirname(__file__), "..", "test-shards.py"))
ROOT = os.path.normpath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))


def load_module():
    spec = importlib.util.spec_from_file_location("test_shards", SCRIPT)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def run_script(*args, env=None):
    merged = dict(os.environ)
    if env:
        merged.update(env)
    return subprocess.run(
        [sys.executable, "-I", SCRIPT, *args],
        cwd=ROOT, capture_output=True, text=True, env=merged,
    )


class WindowsShardsTest(unittest.TestCase):
    def test_impacted_file_output_unchanged(self):
        with tempfile.NamedTemporaryFile("w", suffix=".log", delete=False) as f:
            f.write("core/citrus-api\n")
            impacted = f.name
        try:
            result = run_script(impacted)
        finally:
            os.unlink(impacted)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(
            result.stdout.strip(),
            json.dumps({"include": [{"shard": "core", "modules": "core/citrus-api"}]}),
        )

    def test_windows_excludes_and_splits_tiers(self):
        result = run_script("--windows")
        self.assertEqual(result.returncode, 0, result.stderr)
        matrix = json.loads(result.stdout)["include"]
        shards = {entry["shard"]: entry for entry in matrix}
        units = shards["unit-only"]
        self.assertEqual(units["modules"], "connectors/citrus-playwright")
        self.assertEqual(units["maven_args"], "-Dskip.integration.tests=true")
        for entry in matrix:
            self.assertNotIn("connectors/citrus-testcontainers", entry["modules"])
            self.assertNotIn("tools/cucumber-steps/citrus-cucumber-jdbc", entry["modules"])
            if entry["shard"] != "unit-only":
                self.assertEqual(entry["maven_args"], "")
        camel = shards["camel"]
        self.assertEqual(camel["modules"], "endpoints/citrus-camel")

    def test_windows_without_summary_file(self):
        env = {k: v for k, v in os.environ.items() if k != "GITHUB_STEP_SUMMARY"}
        result = subprocess.run(
            [sys.executable, "-I", SCRIPT, "--windows"],
            cwd=ROOT, capture_output=True, text=True, env=env,
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        json.loads(result.stdout)

    def test_windows_summary_lists_reasons(self):
        with tempfile.NamedTemporaryFile("w", suffix=".md", delete=False) as f:
            summary = f.name
        try:
            result = run_script("--windows", env={"GITHUB_STEP_SUMMARY": summary})
            self.assertEqual(result.returncode, 0, result.stderr)
            with open(summary, encoding="utf-8") as handle:
                text = handle.read()
            self.assertIn("connectors/citrus-testcontainers", text)
            self.assertIn("connectors/citrus-playwright", text)
            self.assertIn("Linux containers", text)
        finally:
            os.unlink(summary)

    def test_windows_rejects_impacted_file(self):
        with tempfile.NamedTemporaryFile("w", suffix=".log", delete=False) as f:
            f.write("core/citrus-api\n")
            impacted = f.name
        try:
            result = run_script("--windows", impacted)
        finally:
            os.unlink(impacted)
        self.assertNotEqual(result.returncode, 0)

    def test_rejects_unknown_tier_module(self):
        module = load_module()
        module.WINDOWS_EXCLUDED = dict(module.WINDOWS_EXCLUDED, **{"core/no-such-module": "stale"})
        with self.assertRaises(ValueError):
            module.validate_windows_tiers([
                "core/citrus-api",
                "connectors/citrus-testcontainers",
                "tools/cucumber-steps/citrus-cucumber-testcontainers",
                "tools/cucumber-steps/citrus-cucumber-jdbc",
                "connectors/citrus-playwright",
            ])


if __name__ == "__main__":
    unittest.main()
