#!/usr/bin/env python3
"""Stage the pinned GPL upstream and our patches into one independent Gradle project."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[2]
PROJECT = ROOT / "brave-morphe"
LOCK = json.loads((PROJECT / "kveld-upstream.lock.json").read_text())
PACKAGE = Path("patches/src/main/kotlin/app/morphe/patches")
LOCAL = "app.trashvsgarbage.patches.brave"


def git(*args):
    return subprocess.check_output(
        ["git", *map(str, args)], text=True, timeout=180,
        env={**os.environ, "GIT_TERMINAL_PROMPT": "0"},
    ).strip()


def upstream(temp, archive):
    if archive:
        digest = hashlib.sha256()
        with archive.open("rb") as stream:
            for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                digest.update(chunk)
        if digest.hexdigest() != LOCK["archive_sha256"]:
            raise RuntimeError("Kveld archive SHA-256 mismatch")
        with zipfile.ZipFile(archive) as z:
            if z.comment.decode("ascii") != LOCK["commit"]:
                raise RuntimeError("Kveld archive commit mismatch")
            z.extractall(temp)
        return temp / "kveld-morphe-patches"
    failures = []
    for i, url in enumerate(LOCK["remotes"]):
        source = temp / ("upstream-" + str(i))
        source.mkdir()
        try:
            git("-C", source, "init", "-q")
            git("-C", source, "fetch", "--no-tags", "--depth=1", url, LOCK["commit"])
            if git("-C", source, "rev-parse", "FETCH_HEAD") != LOCK["commit"]:
                raise RuntimeError("Unexpected upstream commit")
            git("-C", source, "checkout", "--detach", "-q", "FETCH_HEAD")
            return source
        except (subprocess.SubprocessError, RuntimeError) as error:
            failures.append(f"{url}: {error}")
    raise RuntimeError("Unable to fetch pinned Kveld source:\n" + "\n".join(failures))


def replace_once(path, old, new):
    source = path.read_text()
    if source.count(old) != 1:
        raise RuntimeError(f"Unexpected upstream source: {path.name}")
    path.write_text(source.replace(old, new))


def stage(source, output):
    catalog = json.loads((source / "patches-list.json").read_text())
    if catalog["version"] != LOCK["version"] or len(catalog["patches"]) != LOCK["catalog_patches"]:
        raise RuntimeError("Unexpected upstream catalog")
    if output.exists():
        raise RuntimeError(f"Output already exists: {output}")
    shutil.copytree(PROJECT, output, ignore=shutil.ignore_patterns(".gradle", "build", ".git", "*.apk", "*.mpp"))
    dest = output / PACKAGE
    # Filter before copying, not after. Keep root-level source files and
    # the exact same pinned package subset.
    package_source = source / PACKAGE
    keep = {"brave", "chromium", "universal", "shared"}
    directories = {p.name for p in package_source.iterdir() if p.is_dir()}
    if not {"brave", "universal", "shared"}.issubset(directories):
        raise RuntimeError(f"Unexpected Kveld package layout: {sorted(directories)}")
    removed = sorted(directories - keep)
    shutil.copytree(package_source, dest, ignore=lambda directory, names:
                    removed if Path(directory) == package_source else [])
    # Retain shared Android extension sources for retained patch dependencies.
    shutil.copytree(source / "extensions", output / "extensions")
    print(f"Excluded Kveld app-specific packages: {', '.join(removed)}")
    credits = output / "third-party" / "kveld"
    credits.mkdir(parents=True)
    for name in ("LICENSE", "NOTICE", "README.md", "patches-list.json"):
        shutil.copy2(source / name, credits / name)
    shutil.copytree(source / "docs", credits / "docs")
    shutil.copy2(ROOT / "LICENSE", output / "LICENSE")

    # The original Origin patch enables the exact services our debloat patch
    # disables. Do not expose it or its setup components in the combined MPP.
    (dest / "brave" / "BraveOriginPatch.kt").unlink()

    # Share the already audited compatibility object and manifest patch.
    constants = dest / "shared" / "Constants.kt"
    original = constants.read_text()
    updated, count = re.subn(
        r"    val COMPATIBILITY_BRAVE = Compatibility\(\n.*?\n    \)\n",
        "    val COMPATIBILITY_BRAVE = " + LOCAL + ".braveCompatibility\n",
        original, count=1, flags=re.S,
    )
    if count != 1 or 'BRAVE_TARGET_VERSION = "1.100.59"' not in original:
        raise RuntimeError("Brave compatibility fingerprint changed")
    constants.write_text(updated)
    extraction = dest / "brave" / "BraveNativeExtractionPatch.kt"
    extraction.write_text(
        "package app.morphe.patches.brave\n\n"
        "// Trash Vs Garbage: share the existing native extraction dependency.\n"
        "internal val braveNativeExtractionPatch = " + LOCAL + ".nativeExtraction\n"
    )

    # No new Brave feature should be silently enabled in a previously
    # validated installation. Only patch declarations, not option defaults.
    changed = 0
    for directory in ("brave", "chromium"):
        for path in (dest / directory).glob("*.kt"):
            text = path.read_text()
            text, n = re.subn(
                r"(\b(?:bytecodePatch|resourcePatch|rawResourcePatch)\(\s*\n"
                r"\s*name\s*=\s*\"[^\"]+\",\s*\n"
                r"\s*description\s*=\s*\"[^\"]*\",\s*\n"
                r"\s*default\s*=\s*)true\b",
                r"\g<1>false", text,
            )
            if n:
                path.write_text(text)
                changed += n
    # 10 default-enabled Brave patches in 2.12.1 including the removed Origin.
    expected = sum(
        p["default"] and p["name"] != "Brave Origin" and
        any(c["packageName"] == "com.brave.browser" for c in (p["compatiblePackages"] or []))
        for p in catalog["patches"]
    )
    if changed != expected:
        raise RuntimeError(f"Expected {expected} Brave default changes, got {changed}")

    (credits / "TVG-MODIFICATIONS.md").write_text(
        "# Imported Kveld patches\n\n"
        f"Upstream {LOCK['version']}, commit {LOCK['commit']}.\n\n"
        "Original project: https://codeberg.org/kveld9/kveld-morphe-patches\n"
        "Copyright and license: see upstream LICENSE and NOTICE.\n\n"
        "Changes: omit Brave Origin (conflicts with TVG debloat), use TVG Brave compatibility "
        "and native extraction, make new Brave patches opt-in. Import only Brave, "
        "Chromium, universal and shared Kotlin packages; retain shared extension "
        "sources and option defaults. Excluded packages: " + ", ".join(removed) + ". The copied "
        "patches-list.json and README are upstream references, not the combined catalog.\n"
    )
    print(f"Staged Kveld {LOCK['version']}: Brave and universal subset; "
          f"{changed} Brave defaults changed to opt-in.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--archive", type=Path, help="Use the exact audited upstream ZIP offline")
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="tvg-kveld-") as directory:
        stage(upstream(Path(directory), args.archive), args.output.resolve())


if __name__ == "__main__":
    main()
