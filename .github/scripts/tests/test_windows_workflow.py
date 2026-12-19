import os
import re
import shutil
import stat
import subprocess
import tempfile
import textwrap
import unittest
from pathlib import Path

WORKFLOW = Path(__file__).resolve().parents[2] / "workflows" / "windows.yml"


def extract_step_run(text, step_name):
    lines = text.splitlines()
    marker = f"      - name: {step_name}"
    start = next(i for i, line in enumerate(lines) if line == marker)
    for i in range(start + 1, len(lines)):
        if lines[i].strip() == "run: |":
            break
    else:
        raise AssertionError(f"no block run in step {step_name}")
    end = i + 1
    while end < len(lines) and (not lines[end].strip() or len(lines[end]) - len(lines[end].lstrip()) > 8):
        end += 1
    return textwrap.dedent("\n".join(lines[i + 1:end]))


def write_fake_gh(bin_dir):
    gh = bin_dir / "gh"
    gh.write_text(
        "#!/usr/bin/env bash\n"
        "printf '%s\\n' \"$@\" >> \"$GH_LOG\"\n"
        "slurp= jq=\n"
        "for arg in \"$@\"; do\n"
        "  [ \"$arg\" = --slurp ] && slurp=1\n"
        "  [ \"$arg\" = --jq ] && jq=1\n"
        "done\n"
        "if [ -n \"$slurp\" ] && [ -n \"$jq\" ]; then\n"
        "  echo 'the `--slurp` option is not supported with `--jq` or `--template`' >&2\n"
        "  exit 1\n"
        "fi\n"
        "case \"$1 $2\" in\n"
        "  \"label create\") exit 0 ;;\n"
        "  \"issue list\") printf '%s' \"${FAKE_ISSUE_NUMBER:-}\" ;;\n"
        "  \"issue comment\"|\"issue create\") exit 0 ;;\n"
        "  \"api \"*) printf 'shards\\ntest · core\\n' ;;\n"
        "  *) exit 1 ;;\n"
        "esac\n",
        encoding="utf-8",
    )
    gh.chmod(gh.stat().st_mode | stat.S_IXUSR)


class WindowsWorkflowTest(unittest.TestCase):
    def setUp(self):
        self.text = WORKFLOW.read_text(encoding="utf-8")

    def test_package_and_unpack_wrapper_jar_without_hidden_artifact_paths(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            home = root / "home"
            runner_temp = root / "runner"
            workspace = root / "workspace"
            (home / ".m2" / "repository" / "org" / "example").mkdir(parents=True)
            (home / ".m2" / "wrapper").mkdir(parents=True)
            (home / ".m2" / "repository" / "org" / "example" / "a.jar").write_text("jar", encoding="utf-8")
            (workspace / ".mvn" / "wrapper").mkdir(parents=True)
            (workspace / ".mvn" / "wrapper" / "maven-wrapper.properties").write_text("x", encoding="utf-8")
            (workspace / ".mvn" / "wrapper" / "maven-wrapper.jar").write_text("wrapper", encoding="utf-8")
            env = dict(os.environ, HOME=str(home), RUNNER_TEMP=str(runner_temp))

            package = extract_step_run(self.text, "Package Maven repository")
            self.assertIn(
                'tar -C "$HOME/.m2" -cf - repository wrapper > "$RUNNER_TEMP/windows-maven-repo/citrus-m2.tar"',
                package,
            )
            result = subprocess.run(["bash", "-ec", package], cwd=workspace, env=env, capture_output=True, text=True)
            self.assertEqual(result.returncode, 0, result.stderr)

            staged = runner_temp / "windows-maven-repo"
            self.assertTrue((staged / "citrus-m2.tar").is_file())
            self.assertTrue((staged / "maven-wrapper.jar").is_file())
            self.assertFalse((staged / ".mvn").exists())

            # upload-artifact omits hidden files by default: copy only non-hidden entries.
            downloaded = runner_temp / "windows-repo"
            downloaded.mkdir()
            shutil.copy2(staged / "citrus-m2.tar", downloaded / "citrus-m2.tar")
            shutil.copy2(staged / "maven-wrapper.jar", downloaded / "maven-wrapper.jar")

            unpack_workspace = root / "unpack"
            (unpack_workspace / ".mvn" / "wrapper").mkdir(parents=True)
            unpack = extract_step_run(self.text, "Unpack Maven repository")
            self.assertIn(
                'tar -C "$HOME/.m2" -xf - < "$RUNNER_TEMP/windows-repo/citrus-m2.tar"',
                unpack,
            )
            result = subprocess.run(["bash", "-ec", unpack], cwd=unpack_workspace, env=env, capture_output=True, text=True)
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertEqual((unpack_workspace / ".mvn" / "wrapper" / "maven-wrapper.jar").read_text(), "wrapper")
            self.assertTrue((home / ".m2" / "repository" / "org" / "example" / "a.jar").is_file())

    def test_report_job_uses_only_needed_permissions(self):
        report = self.text[self.text.index("  report:"):self.text.index("  tracking-issue:")]
        self.assertIn("checks: write", report)
        self.assertIn("actions: read", report)
        self.assertNotIn("pull-requests: write", report)

    def test_camel_mongodb_its_disabled_on_windows(self):
        for name in ("CamelMongoDbIT", "CamelMongoDbDslIT", "CamelMongoDbSpringIT"):
            source = (WORKFLOW.parents[2] / "endpoints" / "citrus-camel" / "src" / "test" / "java"
                      / "org" / "citrusframework" / "camel" / "integration" / f"{name}.java").read_text(encoding="utf-8")
            self.assertIn("import org.junit.jupiter.api.condition.DisabledOnOs;", source)
            self.assertIn("import org.junit.jupiter.api.condition.OS;", source)
            self.assertRegex(source, r"(?m)^@DisabledOnOs\(OS\.WINDOWS\)$")

    def test_tracking_issue_runs_for_shards_failure_and_lists_failed_jobs(self):
        tracking = self.text[self.text.index("  tracking-issue:"):]
        self.assertRegex(tracking, r"(?m)^    needs: \[shards, compile, test\]$")
        self.assertIn("needs.shards.result", tracking)
        self.assertIn("actions: read", tracking)

        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            bin_dir = root / "bin"
            bin_dir.mkdir()
            write_fake_gh(bin_dir)
            log = root / "gh.log"
            env = {
                "PATH": f"{bin_dir}:{os.environ['PATH']}",
                "GH_TOKEN": "test-token",
                "GH_LOG": str(log),
                "GITHUB_REPOSITORY": "citrusframework/citrus",
                "GITHUB_RUN_ID": "42",
                "RUN_URL": "https://github.com/citrusframework/citrus/actions/runs/42",
                "RESULTS": "shards=failure compile=skipped test=skipped",
            }
            script = extract_step_run(self.text, "Open or update tracking issue")
            result = subprocess.run(["bash", "-ec", script], env=env, capture_output=True, text=True)
            self.assertEqual(result.returncode, 0, result.stderr)
            calls = log.read_text(encoding="utf-8")
            self.assertIn("repos/citrusframework/citrus/actions/runs/42/jobs", calls)
            self.assertIn("https://github.com/citrusframework/citrus/actions/runs/42", calls)
            self.assertIn("shards=failure compile=skipped test=skipped", calls)
            self.assertIn("Failed jobs: shards, test · core", calls)
            self.assertIn("--label", calls)
            self.assertIn("windows-nightly", calls)


if __name__ == "__main__":
    unittest.main()
