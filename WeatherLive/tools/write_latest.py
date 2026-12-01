"""Write WeatherLive/releases/latest.json for the in-app updater.

Usage: python3 write_latest.py <apk in WeatherLive/releases> <versionCode> <versionName> [notes]
"""
import hashlib
import json
import os
import sys

apk, code, name = sys.argv[1], int(sys.argv[2]), sys.argv[3]
notes = sys.argv[4] if len(sys.argv) > 4 else ""
releases = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "releases")
with open(os.path.join(releases, apk), "rb") as f:
    sha = hashlib.sha256(f.read()).hexdigest()
with open(os.path.join(releases, "latest.json"), "w", encoding="utf-8") as f:
    json.dump({"versionCode": code, "versionName": name, "apk": apk, "sha256": sha, "notes": notes}, f, ensure_ascii=False, indent=2)
    f.write("\n")
print(name, code, sha)
