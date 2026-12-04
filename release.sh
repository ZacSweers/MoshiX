#!/usr/bin/env bash

set -euo pipefail

die() {
    echo "$*" >&2
    exit 1
}

# Use the last stable changelog heading as the base for version bumps.
previous=$(awk '/^[0-9]+\.[0-9]+\.[0-9]+$/ { print; exit }' CHANGELOG.md)
[[ -n "$previous" ]] || die "Missing previous stable release in CHANGELOG.md"
[[ $# -le 1 ]] || die "Usage: $0 [version | --major | --minor | --patch]"
version=${1:---patch}
IFS=. read -r major minor patch <<< "$previous"
case "$version" in
    --major) version="$((major + 1)).0.0" ;;
    --minor) version="$major.$((minor + 1)).0" ;;
    --patch) version="$major.$minor.$((patch + 1))" ;;
esac
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+(-[A-Za-z0-9][A-Za-z0-9.-]*)?$ ]] || die "Invalid release version: $version"
IFS=. read -r major minor patch <<< "${version%%-*}"
snapshot="$major.$((minor + 1)).0-SNAPSHOT"

[[ "$(git branch --show-current)" == main ]] || die "Run the release from main."
[[ -z "$(git status --porcelain)" ]] || die "Commit or stash changes before releasing."
gh auth status --hostname github.com >/dev/null
if git show-ref --verify --quiet "refs/tags/$version"; then
    die "Tag $version already exists locally."
fi
remote_tag=$(git ls-remote --tags origin "refs/tags/$version")
[[ -z "$remote_tag" ]] || die "Tag $version already exists on origin."

notes=$(mktemp)
trap 'rm -f "$notes"' EXIT

# Keep the Unreleased heading for the next cycle and reuse its current notes on GitHub.
python3 - "$version" "$notes" <<'PY'
from datetime import date
from pathlib import Path
import re
import sys

version, notes_file = sys.argv[1:]
changelog = Path("CHANGELOG.md")
text = changelog.read_text()
header = re.search(r"^\*\*Unreleased\*\*\n-+\n", text, re.MULTILINE)
if not header:
    sys.exit("Missing Unreleased heading in CHANGELOG.md")
following = text[header.end():]
release = re.search(r"^\d+\.\d+\.\d+(?:-[\w.-]+)?\n-+$", following, re.MULTILINE)
if not release:
    sys.exit("Missing release heading after Unreleased")
body = following[:release.start()].strip("\n")
if not body.strip():
    sys.exit("Add release notes under Unreleased before releasing.")
notes = re.sub(r"\[(@[\w-]+)\]\(https://github\.com/[\w-]+/?\)", r"\1", body)
Path(notes_file).write_text(notes + "\n")
heading = f"{version}\n{'-' * len(version)}\n\n_{date.today().isoformat()}_"
changelog.write_text(f"{text[:header.end()]}\n{heading}\n\n{body}\n\n{following[release.start():]}")
PY

set_version() {
    RELEASE_VERSION="$1" perl -pi -e 's/^VERSION_NAME=.*/VERSION_NAME=$ENV{RELEASE_VERSION}/' gradle.properties moshi-ir/moshi-gradle-plugin/gradle.properties
}

set_version "$version"
git commit -am "Prepare for release $version."
git tag -a "$version" -m "Version $version"
bash -e ./publish.sh

set_version "$snapshot"
git commit -am "Prepare next development version."
git push --atomic origin main "refs/tags/$version"

# Append GitHub's generated changes since the previous stable release.
args=(--verify-tag --title "$version" --notes-file "$notes" --generate-notes --notes-start-tag "$previous")
if [[ "$version" == *-* ]]; then
    args+=(--prerelease)
fi
gh release create "$version" --repo ZacSweers/MoshiX "${args[@]}"
