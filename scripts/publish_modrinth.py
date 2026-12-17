#!/usr/bin/env python3
"""Publishes every BLBX JAR of the current version to Modrinth.

Dry run (default, publishes nothing):  python scripts/publish_modrinth.py
Publish:                               python scripts/publish_modrinth.py --publish

Publishing needs the MODRINTH_TOKEN environment variable (scope: "Create versions").
Platforms that already have this version on Modrinth are skipped, so it is safe to run again.
"""
import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request
import uuid
from pathlib import Path

API = "https://api.modrinth.com/v2"
PROJECT_ID = "83iYpmV4"
FABRIC_API = {"project_id": "P7dR8mSH", "dependency_type": "required"}
ROOT = Path(__file__).resolve().parent.parent

# module, JAR prefix, Modrinth loaders, oldest and newest Minecraft version (None = latest release), dependencies
ARTIFACTS = [
    ("bukkit", "BetterLANBroadcasterX", ["bukkit", "spigot", "paper", "purpur", "folia"], "1.18", None, []),
    ("velocity", "BetterLANBroadcasterX-Velocity", ["velocity"], "1.18", None, []),
    ("bungeecord", "BetterLANBroadcasterX-Bungee", ["bungeecord", "waterfall"], "1.18", None, []),
    ("sponge", "BetterLANBroadcasterX-Sponge", ["sponge"], "1.19.4", "1.21.10", []),  # built for SpongeAPI 10, tested on 1.21.10
    ("fabric", "BetterLANBroadcasterX-Fabric", ["fabric"], "26.1", "26.4", [FABRIC_API]),
    ("neoforge", "BetterLANBroadcasterX-NeoForge", ["neoforge"], "26.1", "26.4", []),
]


def request(path, data=None, headers=None):
    req = urllib.request.Request(API + path, data=data, headers={"User-Agent": "blbx-release-script", **(headers or {})})
    with urllib.request.urlopen(req, timeout=120) as response:
        return json.load(response)


def minecraft_releases():
    """Every Minecraft release, newest first."""
    return [v["version"] for v in request("/tag/game_version") if v["version_type"] == "release"]


def upload(metadata, jar, token):
    boundary = uuid.uuid4().hex
    body = b"".join([
        f'--{boundary}\r\nContent-Disposition: form-data; name="data"\r\n'
        f"Content-Type: application/json\r\n\r\n{json.dumps(metadata)}\r\n".encode(),
        f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{jar.name}"\r\n'
        "Content-Type: application/java-archive\r\n\r\n".encode(),
        jar.read_bytes(),
        f"\r\n--{boundary}--\r\n".encode(),
    ])
    return request("/version", body, {
        "Authorization": token,
        "Content-Type": f"multipart/form-data; boundary={boundary}",
    })


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--publish", action="store_true", help="really publish instead of only showing what would be sent")
    args = parser.parse_args()

    token = os.environ.get("MODRINTH_TOKEN", "").strip()
    if args.publish and not token:
        sys.exit("MODRINTH_TOKEN is not set.")

    version = re.search(r'version = "([^"]+)"', (ROOT / "build.gradle.kts").read_text("utf-8")).group(1)
    changelog = (ROOT / f"docs/releases/CHANGELOG_{version}.md").read_text("utf-8")
    releases = minecraft_releases()
    published = {
        loader
        for item in request(f"/project/{PROJECT_ID}/version")
        if item["version_number"] == version
        for loader in item["loaders"]
    }

    # Check every file first so a missing JAR never leaves a half-published release.
    jobs = []
    for module, prefix, loaders, oldest, newest, dependencies in ARTIFACTS:
        jar = ROOT / f"blbx-platform-{module}/build/libs/{prefix}-{version}.jar"
        if not jar.is_file():
            sys.exit(f"Missing {jar}. Run the Gradle build first.")
        first = releases.index(newest) if newest else 0
        jobs.append((jar, loaders, releases[first : releases.index(oldest) + 1], dependencies))

    for jar, loaders, minecraft, dependencies in jobs:
        label = f"{jar.name} [{', '.join(loaders)}] Minecraft {minecraft[-1]} - {minecraft[0]}"
        if published.intersection(loaders):
            print(f"SKIP     {label} (already on Modrinth)")
            continue
        if not args.publish:
            print(f"DRY RUN  {label}, {jar.stat().st_size // 1024} KiB, changelog {len(changelog)} characters")
            continue
        metadata = {
            "project_id": PROJECT_ID,
            "name": f"BetterLANBroadcaster X {version}",
            "version_number": version,
            "changelog": changelog,
            "version_type": "release",
            "loaders": loaders,
            "game_versions": minecraft,
            "dependencies": dependencies,
            "featured": False,
            "file_parts": ["file"],
            "primary_file": "file",
        }
        try:
            result = upload(metadata, jar, token)
        except urllib.error.HTTPError as error:
            sys.exit(f"Modrinth rejected {jar.name}: HTTP {error.code} {error.read().decode('utf-8', 'replace')}")
        print(f"OK       {label} -> https://modrinth.com/plugin/{PROJECT_ID}/version/{result['id']}")


if __name__ == "__main__":
    main()
