"""Select Gitea native workers and verify the two jars exported for ACodeCI."""

import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tomllib
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parents[1]
OPTIONAL_PLATFORMS = ("windows-x64", "linux-arm64", "macos-arm64", "macos-x64")


def plan():
    jobs = [{"platform": "linux-x64", "runner": "acode-release"}]
    for platform in OPTIONAL_PLATFORMS:
        variable = "YOICHAT_" + platform.upper().replace("-", "_") + "_RUNNER"
        runner = os.environ.get(variable, "").strip()
        if runner:
            jobs.append({"platform": platform, "runner": runner})
    print("matrix=" + json.dumps({"include": jobs}))


def verify_jar(path, loader, version, platforms):
    with ZipFile(path) as jar:
        if loader == "fabric":
            mod = json.loads(jar.read("fabric.mod.json"))
            identity = mod["id"], mod["version"]
        else:
            mod, = tomllib.loads(jar.read("META-INF/neoforge.mods.toml").decode())["mods"]
            identity = mod["modId"], mod["version"]
        if identity != ("yoichat", version):
            raise ValueError(f"{path.name}: unexpected mod ID or version {identity}")

        entries = [p for p in jar.namelist() if p.startswith("natives/") and not p.endswith("/")]
        expected = set()
        bundles = {}
        for platform in platforms:
            prefix = f"natives/{platform}/"
            prefix_lib, suffix = {
                "windows": ("", ".dll"), "linux": ("lib", ".so"), "macos": ("lib", ".dylib")
            }[platform.split("-")[0]]
            libraries = sorted(prefix + prefix_lib + name + suffix for name in ("yoichat", "livekit", "livekit_ffi"))
            expected.update([prefix + "bundle-id", *libraries])
            digest = hashlib.sha256()
            for library in libraries:
                if jar.getinfo(library).file_size == 0:
                    raise ValueError(f"{path.name}: empty native library {library}")
                with jar.open(library) as stream:
                    while chunk := stream.read(1 << 20):
                        digest.update(chunk)
            if jar.read(prefix + "bundle-id").decode("ascii") != digest.hexdigest():
                raise ValueError(f"{path.name}: native bundle checksum mismatch for {platform}")
            bundles[platform] = digest.hexdigest()
        if sorted(entries) != sorted(expected):
            raise ValueError(f"{path.name}: unexpected or duplicate native files")
        return bundles


def package():
    commit = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip()
    if commit != os.environ["CANDIDATE_COMMIT"]:
        raise ValueError("Checkout differs from the workflow revision")
    platforms = [job["platform"] for job in json.loads(os.environ["NATIVE_MATRIX"])["include"]]
    if not platforms or not set(platforms) <= {"linux-x64", *OPTIONAL_PLATFORMS}:
        raise ValueError(f"Invalid target platforms: {platforms}")
    properties = dict(line.split("=", 1) for line in (ROOT / "gradle.properties").read_text().splitlines()
                      if "=" in line and not line.startswith(("#", "!")))
    version = properties["version"]
    minecraft = properties["minecraft_version"]
    output = ROOT / "build/candidate"
    output.mkdir(parents=True, exist_ok=True)
    artifacts = {}
    native_bundles = None
    for loader in ("fabric", "neoforge"):
        source = ROOT / loader / f"build/libs/yoichat-{loader}-{minecraft}-{version}.jar"
        bundles = verify_jar(source, loader, version, platforms)
        if native_bundles is not None and bundles != native_bundles:
            raise ValueError("Fabric and NeoForge contain different native libraries")
        native_bundles = bundles
        target = output / f"yoichat-{loader}.jar"
        shutil.copyfile(source, target)
        with target.open("rb") as stream:
            artifacts[loader] = {"file": target.name, "sha256": hashlib.file_digest(stream, "sha256").hexdigest()}
    manifest = {
        "schemaVersion": 1, "repository": os.environ["CANDIDATE_REPOSITORY"], "sourceCommit": commit,
        "runId": os.environ["CANDIDATE_RUN"], "minecraftVersion": minecraft, "modVersion": version,
        "nativeBundles": native_bundles, "artifacts": artifacts,
    }
    (output / "candidate.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    print(f"Verified Fabric and NeoForge candidates for {', '.join(platforms)} at {commit}")


if __name__ == "__main__":
    if sys.argv[1:] == ["plan"]:
        plan()
    elif sys.argv[1:] == ["package"]:
        package()
    else:
        raise SystemExit("usage: candidate.py {plan|package}")
