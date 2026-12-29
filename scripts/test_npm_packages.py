"""Check npm package staging for the release binaries (scripts/ci/npm-packages.py)."""

import io
import json
import os
import stat
from pathlib import Path
import runpy
import tarfile
import tempfile
import unittest
from unittest import mock


npm_packages = runpy.run_path(str(Path(__file__).parent / "ci" / "npm-packages.py"))


def write_archive(dist, tag, target, binary, content=b"binary"):
    folder = f"rtok-{tag}-{target}"
    with tarfile.open(Path(dist) / f"{folder}.tar.gz", "w:gz") as tar:
        for name, data in ((f"{folder}/README.md", b"readme"), (f"{folder}/{binary}", content)):
            info = tarfile.TarInfo(name)
            info.size = len(data)
            tar.addfile(info, io.BytesIO(data))


class NpmPackagesTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.dist = Path(self.tmp.name) / "dist"
        self.dist.mkdir()
        self.out = Path(self.tmp.name) / "out"

    def release(self, tag="v0.21.0", windows=True):
        write_archive(self.dist, tag, "macosArm64", "rtok", b"mac")
        write_archive(self.dist, tag, "linuxX64", "rtok", b"linux")
        if windows:
            write_archive(self.dist, tag, "mingwX64", "rtok.exe", b"windows")

    def package(self, directory):
        return json.loads((self.out / directory / "package.json").read_text(encoding="utf-8"))

    def test_stage_stamps_version_and_copies_binaries(self):
        self.release()
        version, staged = npm_packages["stage"](self.dist, "v0.21.0", self.out)
        self.assertEqual("0.21.0", version)
        self.assertEqual(["rtok-darwin-arm64", "rtok-linux-x64", "rtok-win32-x64", "rtok"],
                         [name for name, _ in staged])
        main = self.package("rtok")
        self.assertEqual("0.21.0", main["version"])
        self.assertEqual({"rtok-darwin-arm64": "0.21.0", "rtok-linux-x64": "0.21.0", "rtok-win32-x64": "0.21.0"},
                         main["optionalDependencies"])
        self.assertNotIn("scripts", main)
        self.assertEqual(b"mac", (self.out / "darwin-arm64/bin/rtok").read_bytes())
        self.assertEqual(b"linux", (self.out / "linux-x64/bin/rtok").read_bytes())
        self.assertEqual(b"windows", (self.out / "win32-x64/bin/rtok.exe").read_bytes())
        # Windows does not store POSIX execute bits for extensionless files.
        if os.name == "posix":
            expected_execute = stat.S_IXUSR | stat.S_IXGRP | stat.S_IXOTH
            for platform_dir in ("darwin-arm64", "linux-x64", "win32-x64"):
                binary = "rtok.exe" if platform_dir == "win32-x64" else "rtok"
                mode = (self.out / platform_dir / "bin" / binary).stat().st_mode
                self.assertEqual(expected_execute, mode & expected_execute)
        self.assertEqual(["glibc"], self.package("linux-x64")["libc"])
        self.assertEqual(["win32"], self.package("win32-x64")["os"])

    def test_stage_requests_executable_mode_for_every_binary(self):
        self.release()
        calls = []
        original = Path.chmod

        def record(path, mode, *args, **kwargs):
            calls.append((path, mode))
            return original(path, mode, *args, **kwargs)

        with mock.patch.object(Path, "chmod", record):
            npm_packages["stage"](self.dist, "v0.21.0", self.out)
        expected_mode = stat.S_IRWXU | stat.S_IRGRP | stat.S_IXGRP | stat.S_IROTH | stat.S_IXOTH
        self.assertEqual([
            (self.out / "darwin-arm64/bin/rtok", expected_mode),
            (self.out / "linux-x64/bin/rtok", expected_mode),
            (self.out / "win32-x64/bin/rtok.exe", expected_mode),
        ], calls)

    def test_templates_keep_placeholder_version(self):
        templates = Path(__file__).resolve().parents[1] / "npm"
        for package_json in templates.rglob("package.json"):
            with self.subTest(package=package_json.parent.name):
                self.assertEqual("0.0.0", json.loads(package_json.read_text(encoding="utf-8"))["version"])

    def test_prerelease_uses_next_tag(self):
        self.assertEqual("next", npm_packages["dist_tag"]("0.21.0-alpha.1"))
        self.assertEqual("latest", npm_packages["dist_tag"]("0.21.0"))

    def test_missing_archive_fails_unless_stubbed(self):
        self.release(windows=False)
        with self.assertRaisesRegex(ValueError, "missing rtok-v0.21.0-mingwX64.tar.gz"):
            npm_packages["stage"](self.dist, "0.21.0", self.out)
        npm_packages["stage"](self.dist, "0.21.0", self.out, stub_missing=True)
        self.assertTrue((self.out / "win32-x64/bin/rtok.exe").is_file())

    def test_archive_of_another_version_is_not_used(self):
        self.release(tag="v0.20.1")
        with self.assertRaisesRegex(ValueError, "missing rtok-v0.21.0-macosArm64.tar.gz"):
            npm_packages["stage"](self.dist, "0.21.0", self.out)

    def test_invalid_version_fails(self):
        with self.assertRaisesRegex(ValueError, "invalid release version"):
            npm_packages["normalize_version"]("latest")

    def test_only_a_published_github_release_reaches_npm(self):
        workflows = Path(__file__).resolve().parents[1] / ".github" / "workflows"
        real = "npm-packages.py publish --packages \"$RUNNER_TEMP/npm\"\n"
        publishing = [path for path in sorted(workflows.glob("*.yml")) if real in path.read_text(encoding="utf-8")]
        self.assertEqual(["npm-publish.yml"], [path.name for path in publishing])
        text = publishing[0].read_text(encoding="utf-8")
        self.assertIn('"on":\n  release:\n    types:\n      - published\n  workflow_dispatch:', text)
        self.assertLess(text.index("--jq .draft"), text.index(real))
        self.assertNotIn("--stub-missing", text)

    def test_publish_order_and_skip_existing(self):
        self.release()
        npm_packages["stage"](self.dist, "0.21.0", self.out)
        calls = []

        def fake_run(command, cwd, check, shell):
            calls.append((Path(cwd).name, command))

        existing = {"rtok-linux-x64"}
        with mock.patch.object(npm_packages["subprocess"], "run", fake_run), \
                mock.patch.dict(npm_packages["publish"].__globals__,
                                {"published": lambda name, version: name in existing}):
            npm_packages["publish"](self.out, dry_run=False)
        self.assertEqual(["darwin-arm64", "win32-x64", "rtok"], [name for name, _ in calls])
        for _, command in calls:
            self.assertIn("--provenance", command)
            self.assertEqual("public", command[command.index("--access") + 1])
            self.assertNotIn("--dry-run", command)

    def test_dry_run_never_skips_and_passes_dry_run(self):
        self.release()
        self.release(tag="v0.21.0-alpha.1"); npm_packages["stage"](self.dist, "0.21.0-alpha.1", self.out)
        calls = []
        with mock.patch.object(npm_packages["subprocess"], "run",
                               lambda command, cwd, check, shell: calls.append(command)), \
                mock.patch.dict(npm_packages["publish"].__globals__,
                                {"published": lambda name, version: True}):
            npm_packages["publish"](self.out, dry_run=True)
        self.assertEqual(4, len(calls))
        for command in calls:
            self.assertIn("--dry-run", command)
            self.assertEqual("next", command[command.index("--tag") + 1])


if __name__ == "__main__":
    unittest.main()
