#!/usr/bin/env python3
"""Build and publish the npm packages that ship the native rtok binaries.

The templates live in npm/: npm/rtok is the main package (a Node.js launcher) and
npm/platforms/<platform> holds one package per release target. See docs/npm.md.

  npm-packages.py stage --dist DIR --version VERSION --out DIR [--stub-missing]
      Copy the templates, stamp VERSION (a release tag with or without the leading "v")
      into every package.json and copy each release binary out of the release archives
      rtok-v<VERSION>-<target>.tar.gz in DIR.
  npm-packages.py stage-release --tag TAG --out DIR [--dist DIR] [--stub-missing]
      Download the archives of the GitHub release TAG with gh (unless --dist is given)
      and stage them. Used by the dry run on pull requests.
  npm-packages.py publish --packages DIR [--dry-run]
      Publish the platform packages first, then the main package, with the exact
      staged version. A package whose version is already on npm is skipped.
  npm-packages.py smoke --packages DIR
      Pack the packages, install them into a temporary project and check that the
      launcher runs the binary for this machine.

--stub-missing is for dry runs only: a release made before a target was built
(Windows archives start after 0.20.1) gets a placeholder binary for that target.
"""

import argparse
import io
import json
import os
from pathlib import Path
import platform
import re
import shutil
import subprocess
import sys
import tarfile
import tempfile
import urllib.error
import urllib.parse
import urllib.request


ROOT = Path(__file__).resolve().parents[2]
TEMPLATES = ROOT / "npm"
MAIN_PACKAGE = "rtok"
REGISTRY = "https://registry.npmjs.org"
VERSION = re.compile(r"(?:0|[1-9][0-9]*)(?:\.(?:0|[1-9][0-9]*)){2}(?:-[0-9A-Za-z.-]+)?")
PLACEHOLDER_VERSION = "0.0.0"
EXECUTABLE_MODE = 0o755
HTTP_NOT_FOUND = 404
HTTP_TIMEOUT_SECONDS = 30

# Release target -> (platform directory under npm/platforms, binary name in the archive and package).
TARGETS = {
    "macosArm64": ("darwin-arm64", "rtok"),
    "linuxX64": ("linux-x64", "rtok"),
    "mingwX64": ("win32-x64", "rtok.exe"),
}


def normalize_version(value):
    version = value[1:] if value.startswith("v") else value
    if not VERSION.fullmatch(version):
        raise ValueError(f"invalid release version: {value!r}")
    return version


def dist_tag(version):
    """Prereleases go to the "next" tag so they never become npm's "latest"."""
    return "next" if "-" in version else "latest"


def extract_binary(archive, target):
    _, binary = TARGETS[target]
    with tarfile.open(archive, "r:gz") as tar:
        members = [m for m in tar.getmembers() if m.isfile() and Path(m.name).name == binary
                   and len(Path(m.name).parts) == 2]
        if len(members) != 1:
            raise ValueError(f"{archive}: expected one {binary} at the archive top level, found {len(members)}")
        return tar.extractfile(members[0]).read()


def find_archive(dist, target, version, stub_missing=False):
    expected = Path(dist) / f"rtok-v{version}-{target}.tar.gz"
    if expected.is_file():
        return expected
    if stub_missing:
        _, binary = TARGETS[target]
        stub = Path(dist) / f"stub-rtok-v{version}-{target}.tar.gz"
        data = f"stub {binary} for the npm dry run\n".encode()
        info = tarfile.TarInfo(f"rtok-v{version}-{target}/{binary}")
        info.size = len(data)
        info.mode = EXECUTABLE_MODE
        with tarfile.open(stub, "w:gz") as tar:
            tar.addfile(info, io.BytesIO(data))
        print(f"::warning::{expected.name} is missing; the dry run uses a placeholder {binary}")
        return stub
    raise ValueError(f"{dist}: missing {expected.name}")


def stamp(package_json, version):
    data = json.loads(package_json.read_text(encoding="utf-8"))
    if data.get("version") != PLACEHOLDER_VERSION:
        raise ValueError(f"{package_json}: template version must be {PLACEHOLDER_VERSION}")
    data["version"] = version
    for name in data.get("optionalDependencies", {}):
        data["optionalDependencies"][name] = version
    package_json.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
    return data["name"]


def stage(dist, version, out, stub_missing=False):
    version = normalize_version(version)
    out = Path(out)
    if out.exists():
        shutil.rmtree(out)
    staged = []
    for target, (platform_dir, binary) in TARGETS.items():
        archive = find_archive(dist, target, version, stub_missing)
        package = out / platform_dir
        shutil.copytree(TEMPLATES / "platforms" / platform_dir, package)
        (package / "bin").mkdir()
        destination = package / "bin" / binary
        destination.write_bytes(extract_binary(archive, target))
        destination.chmod(EXECUTABLE_MODE)
        staged.append((stamp(package / "package.json", version), package))
    main = out / MAIN_PACKAGE
    shutil.copytree(TEMPLATES / MAIN_PACKAGE, main)
    staged.append((stamp(main / "package.json", version), main))
    return version, staged


def download_release(tag, dist):
    Path(dist).mkdir(parents=True, exist_ok=True)
    subprocess.run(["gh", "release", "download", tag, "--pattern", "rtok-*.tar.gz", "--dir", str(dist),
                    "--clobber"], check=True)


def published(name, version):
    url = f"{REGISTRY}/{urllib.parse.quote(name, safe='@')}/{urllib.parse.quote(version)}"
    try:
        with urllib.request.urlopen(url, timeout=HTTP_TIMEOUT_SECONDS) as response:
            return response.status != HTTP_NOT_FOUND
    except urllib.error.HTTPError as error:
        if error.code == HTTP_NOT_FOUND:
            return False
        raise


def publish(packages, dry_run):
    packages = Path(packages)
    version = json.loads((packages / MAIN_PACKAGE / "package.json").read_text(encoding="utf-8"))["version"]
    # Platform packages first, the main package last: the launcher must never be
    # installable before the binaries it points at exist.
    order = [packages / platform_dir for platform_dir, _ in TARGETS.values()] + [packages / MAIN_PACKAGE]
    for package in order:
        data = json.loads((package / "package.json").read_text(encoding="utf-8"))
        name = data["name"]
        if data["version"] != version:
            raise ValueError(f"{package}: version {data['version']} differs from {version}")
        if not dry_run and published(name, version):
            print(f"skip {name}@{version}: already on npm")
            continue
        command = ["npm", "publish", "--access", "public", "--provenance", "--tag", dist_tag(version)]
        if dry_run:
            command.append("--dry-run")
        print(f"{'dry-run ' if dry_run else ''}publish {name}@{version} ({dist_tag(version)})", flush=True)
        subprocess.run(command, cwd=package, check=True, shell=os.name == "nt")


def smoke(packages):
    packages = Path(packages).resolve()
    machine = platform.machine().lower().replace("aarch64", "arm64").replace("amd64", "x64").replace("x86_64", "x64")
    platform_dir = f"{sys.platform}-{machine}"
    if not (packages / platform_dir).is_dir():
        raise ValueError(f"no staged package for this machine ({platform_dir})")
    version = json.loads((packages / MAIN_PACKAGE / "package.json").read_text(encoding="utf-8"))["version"]
    npm = "npm.cmd" if os.name == "nt" else "npm"
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        tarballs = []
        for directory in (platform_dir, MAIN_PACKAGE):
            output = subprocess.run([npm, "pack", "--json", "--pack-destination", str(tmp)], cwd=packages / directory,
                                    check=True, capture_output=True, text=True).stdout
            tarballs.append(str(tmp / json.loads(output)[0]["filename"]))
        project = tmp / "project"
        project.mkdir()
        (project / "package.json").write_text('{"name": "smoke", "private": true}\n', encoding="utf-8")
        subprocess.run([npm, "install", "--no-audit", "--no-fund", *tarballs], cwd=project, check=True)
        launcher = project / "node_modules" / ".bin" / ("rtok.cmd" if os.name == "nt" else "rtok")
        result = subprocess.run([str(launcher), "--version"], check=True, capture_output=True, text=True,
                                shell=os.name == "nt")
        print(result.stdout.strip())
        if result.stdout.strip() != f"rtok {version}":
            raise ValueError(f"expected 'rtok {version}', got {result.stdout.strip()!r}")


def add_stub_flag(parser):
    parser.add_argument("--stub-missing", action="store_true",
                        help="dry run: use a placeholder binary for a target the release does not have")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", required=True)
    stage_parser = commands.add_parser("stage")
    stage_parser.add_argument("--dist", required=True, help="directory with the release archives")
    stage_parser.add_argument("--version", required=True, help="release version or tag, e.g. v0.20.1")
    stage_parser.add_argument("--out", required=True, help="directory for the staged packages")
    add_stub_flag(stage_parser)
    release_parser = commands.add_parser("stage-release")
    release_parser.add_argument("--tag", required=True, help="GitHub release tag, e.g. v0.20.1")
    release_parser.add_argument("--dist", default=None, help="directory that already has the archives")
    release_parser.add_argument("--out", required=True, help="directory for the staged packages")
    add_stub_flag(release_parser)
    publish_parser = commands.add_parser("publish")
    publish_parser.add_argument("--packages", required=True)
    publish_parser.add_argument("--dry-run", action="store_true")
    smoke_parser = commands.add_parser("smoke")
    smoke_parser.add_argument("--packages", required=True)
    args = parser.parse_args(argv)
    try:
        if args.command == "stage":
            version, staged = stage(args.dist, args.version, args.out, args.stub_missing)
        elif args.command == "stage-release":
            with tempfile.TemporaryDirectory() as tmp:
                dist = args.dist or tmp
                if not args.dist:
                    download_release(args.tag, dist)
                version, staged = stage(dist, args.tag, args.out, args.stub_missing)
        elif args.command == "publish":
            publish(args.packages, args.dry_run)
            return
        else:
            smoke(args.packages)
            return
        for name, package in staged:
            print(f"staged {name}@{version} in {package}")
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"npm-packages: {error}") from error


if __name__ == "__main__":
    main()
