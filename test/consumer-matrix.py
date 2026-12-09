#!/usr/bin/env python3
# Copyright (C) 2026 MBanucu
# SPDX-License-Identifier: GPL-3.0-or-later
"""Verify both consumer apps still build against the shared setup framework.

This is the static half of the consumer matrix. It checks the two app checkouts
for the contract the framework repository relies on:

* both pin the same ``termux-setup-framework`` version (advisory by default:
  the pins live in two other repositories, so a drift between them is reported
  but does not fail this repository's required check; ``--require-agreement``
  turns it into an error for the scheduled drift run);
* each main Activity extends the framework's ``SetupActivity``;
* neither app ships a local copy of the setup screens or flow;
* each F-Droid recipe exists and describes the app's Android build.

The YAML recipe is read line by line on purpose: this script is stdlib-only so
the workflow needs no Python dependencies.
"""

from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys
from pathlib import Path

APPS = (
    ("opencode", "opencode-termux-setup", "io.github.mbanucu.opencodesetup"),
    ("freebuff", "freebuff-termux-setup", "io.github.mbanucu.freebuffnative"),
)

SECTION_RE = re.compile(r"^\s*\[([^\]]+)\]\s*(?:#.*)?$")
STRING_SETTING_RE = re.compile(r'^\s*([A-Za-z0-9_.-]+)\s*=\s*"([^"]*)"')
MAIN_ACTIVITY_RE = re.compile(r"\bclass\s+MainActivity\s+extends\s+SetupActivity\b")
LOCAL_CLASS_RE = re.compile(
    r"\bclass\s+(SetupActivity|ConsentDialog|SetupFlow|SetupState)\b"
)
REPO_RE = re.compile(r"^\s*Repo\s*:\s*(https://\S+)\s*$")
SUBDIR_RE = re.compile(r"^\s*subdir\s*:\s*android\s*$")
GRADLE_RE = re.compile(r"^\s*gradle\s*:")


def read_text(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def version_section(path: Path) -> dict[str, str]:
    """Return the string settings under [versions], without a TOML parser."""
    settings: dict[str, str] = {}
    section = None
    for raw in read_text(path).splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        match = SECTION_RE.match(line)
        if match:
            section = match.group(1).strip()
            continue
        if section != "versions":
            continue
        match = STRING_SETTING_RE.match(line)
        if match:
            settings[match.group(1)] = match.group(2)
    return settings


def framework_version(framework_root: Path) -> str | None:
    catalog = framework_root / "gradle/libs.versions.toml"
    if not catalog.is_file():
        return None
    return version_section(catalog).get("projectVersion")


def app_pin(app_root: Path) -> str | None:
    catalog = app_root / "android/gradle/libs.versions.toml"
    if not catalog.is_file():
        return None
    return version_section(catalog).get("termux-setup-framework")


def java_sources(app_root: Path) -> list[Path]:
    source_root = app_root / "android/app/src/main/java"
    if not source_root.is_dir():
        return []
    return sorted(source_root.rglob("*.java"))


def check_main_activity(app_root: Path, label: str, errors: list[str]) -> None:
    matched: list[Path] = []
    for source in java_sources(app_root):
        if MAIN_ACTIVITY_RE.search(read_text(source)):
            matched.append(source)
    if not matched:
        errors.append(
            f"{label}: no `class MainActivity extends SetupActivity` under "
            "android/app/src/main/java"
        )
        return
    relative = matched[0].relative_to(app_root)
    print(f"{label}: main Activity extends SetupActivity ({relative})")


def check_no_local_setup(app_root: Path, label: str, errors: list[str]) -> None:
    found: list[str] = []
    for source in java_sources(app_root):
        for lineno, line in enumerate(read_text(source).splitlines(), 1):
            stripped = line.strip()
            if stripped.startswith(("//", "*", "/*")):
                continue
            match = LOCAL_CLASS_RE.search(line)
            if match:
                found.append(
                    f"{source.relative_to(app_root)}:{lineno}: {match.group(1)}"
                )
    if found:
        errors.append(
            f"{label}: local setup implementation returned: " + ", ".join(found)
        )
        return
    print(f"{label}: no local SetupActivity/ConsentDialog/SetupFlow/SetupState")


def check_recipe(
    app_root: Path, repo: str, package: str, label: str, errors: list[str]
) -> None:
    recipe = app_root / "fdroiddata" / f"{package}.yml"
    if not recipe.is_file():
        errors.append(f"{label}: missing F-Droid recipe fdroiddata/{package}.yml")
        return

    expected_repo = f"https://github.com/MBanucu/{repo}.git"
    repo_values: list[str] = []
    has_subdir = False
    has_gradle = False
    for raw in read_text(recipe).splitlines():
        match = REPO_RE.match(raw)
        if match:
            repo_values.append(match.group(1))
        if SUBDIR_RE.match(raw):
            has_subdir = True
        if GRADLE_RE.match(raw):
            has_gradle = True

    recipe_errors = []
    if expected_repo not in repo_values:
        recipe_errors.append(f"Repo must be {expected_repo}")
    if not has_subdir:
        recipe_errors.append("subdir must be android")
    if not has_gradle:
        recipe_errors.append("no gradle: build line")
    if recipe_errors:
        errors.append(
            f"{label}: F-Droid recipe fdroiddata/{package}.yml: "
            + "; ".join(recipe_errors)
        )
        return
    print(f"{label}: F-Droid recipe is present and points at the Android build")


def head_sha(app_root: Path) -> str:
    try:
        result = subprocess.run(
            ["git", "-C", str(app_root), "rev-parse", "HEAD"],
            check=False,
            capture_output=True,
            text=True,
        )
    except OSError:
        return "unknown"
    if result.returncode != 0:
        return "unknown"
    return result.stdout.strip() or "unknown"


def emit_summary(
    fw_version: str | None,
    app_roots: dict[str, Path],
    pins: dict[str, str | None],
    errors: list[str],
) -> None:
    rows = [
        ("Framework projectVersion", fw_version or "missing"),
    ]
    for label, _, _ in APPS:
        rows.append((f"{label} framework pin", pins[label] or "missing"))
        rows.append((f"{label} HEAD", head_sha(app_roots[label])))
    rows.append(("Result", "fail" if errors else "pass"))

    table = ["| Consumer matrix | value |", "| --- | --- |"]
    table.extend(f"| {name} | `{value}` |" for name, value in rows)
    rendered = "\n".join(table)
    print(rendered)

    summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary_path:
        with open(summary_path, "a", encoding="utf-8") as summary:
            summary.write(rendered + "\n")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--framework-root", type=Path, default=Path("."))
    parser.add_argument(
        "--require-agreement",
        action="store_true",
        help="fail when the two app pins differ (for the scheduled drift check)",
    )
    parser.add_argument("--opencode", type=Path, required=True)
    parser.add_argument("--freebuff", type=Path, required=True)
    args = parser.parse_args()

    framework_root: Path = args.framework_root
    app_roots = {"opencode": args.opencode, "freebuff": args.freebuff}
    errors: list[str] = []

    fw_version = framework_version(framework_root)
    print(f"framework projectVersion: {fw_version or 'missing'}")
    if fw_version is None:
        errors.append(
            "framework: gradle/libs.versions.toml has no [versions] projectVersion"
        )

    pins: dict[str, str | None] = {}
    for label, repo, package in APPS:
        app_root = app_roots[label]
        pin = app_pin(app_root)
        pins[label] = pin
        print(f"{label} termux-setup-framework pin: {pin or 'missing'}")
        if pin is None:
            errors.append(
                f"{label}: android/gradle/libs.versions.toml has no "
                "[versions] termux-setup-framework pin"
            )
        check_main_activity(app_root, label, errors)
        check_no_local_setup(app_root, label, errors)
        check_recipe(app_root, repo, package, label, errors)

    present_pins = {label: pin for label, pin in pins.items() if pin is not None}
    if len(present_pins) == len(APPS) and len(set(present_pins.values())) != 1:
        drift = "app framework pins differ: " + ", ".join(
            f"{label}={pin}" for label, pin in present_pins.items()
        )
        if args.require_agreement:
            errors.append(drift)
        else:
            # The pins are set in the apps' repositories; a framework pull
            # request cannot fix them, so this must not block an unrelated
            # change. The consumer-drift workflow runs this with
            # --require-agreement instead.
            print(
                f"::warning::{drift} (advisory here; the scheduled consumer "
                "drift workflow fails on this)"
            )
    elif len(present_pins) == len(APPS):
        print(
            "app pins agree: "
            + ", ".join(f"{label}={pin}" for label, pin in present_pins.items())
        )
    # The framework's in-development projectVersion deliberately is not part of
    # the comparison: a framework bump has to merge before either app can pin it.

    emit_summary(fw_version, app_roots, pins, errors)

    if errors:
        sys.stdout.flush()
        print("", file=sys.stderr)
        for error in errors:
            print(f"consumer-matrix: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
