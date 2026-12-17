#!/usr/bin/env bash
# Creates a GitHub release for every version tag that has a changelog but no release yet.
# Each version is built and tested from its own tag. Safe to run again: existing releases are never changed.
# Needs the GitHub CLI authenticated through GH_TOKEN.
set -euo pipefail

root=$(git rev-parse --show-toplevel)
published=$(gh release list --limit 100 --json tagName --jq '.[].tagName')

# Oldest first, so GitHub marks the newest version as the latest release.
for tag in $(git tag --list 'v*' --sort=version:refname); do
  version=${tag#v}
  changelog="$root/docs/releases/CHANGELOG_$version.md"
  if [[ ! -f "$changelog" ]] || grep -qxF "$tag" <<<"$published"; then
    continue
  fi

  echo "Building $tag"
  source_dir="$(mktemp -d)/blbx"
  git worktree add --quiet --detach "$source_dir" "$tag"
  (cd "$source_dir" && ./gradlew test build --no-daemon --console=plain)

  # The exact version suffix leaves out the -thin and -sources JARs.
  mapfile -t jars < <(find "$source_dir" -path "*/blbx-platform-*/build/libs/BetterLANBroadcasterX*-$version.jar" | sort)
  if ((${#jars[@]} == 0)); then
    echo "No JARs were built for $tag" >&2
    exit 1
  fi

  gh release create "$tag" "${jars[@]}" --verify-tag --title "$tag" --notes-file "$changelog"
done
