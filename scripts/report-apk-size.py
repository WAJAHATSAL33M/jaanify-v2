#!/usr/bin/env python3
"""Report actual APK archive size and compressed/uncompressed content by group."""
import argparse
from collections import defaultdict
from pathlib import Path
from zipfile import ZipFile

parser = argparse.ArgumentParser()
parser.add_argument("apk", type=Path)
parser.add_argument("--expected-abi")
args = parser.parse_args()

groups = defaultdict(lambda: [0, 0])
abis = set()
native = []
with ZipFile(args.apk) as z:
    for entry in z.infolist():
        path = entry.filename
        if entry.is_dir():
            continue
        if path.startswith("lib/") and path.endswith(".so"):
            parts = path.split("/")
            abis.add(parts[1])
            group = f"Native libraries ({parts[1]})"
            native.append((entry.compress_size, entry.file_size, path))
        elif path.startswith("classes") and path.endswith(".dex"):
            group = "DEX code"
        elif path.startswith("assets/"):
            group = "Assets"
        elif path.startswith("res/") or path == "resources.arsc":
            group = "Android resources"
        else:
            group = "Other"
        groups[group][0] += entry.compress_size
        groups[group][1] += entry.file_size

def mb(n):
    return f"{n / 1_000_000:.2f} MB"

print(f"APK: {args.apk.name} | on disk: {mb(args.apk.stat().st_size)}")
print("Packed ABIs:", ", ".join(sorted(abis)) or "none")
if args.expected_abi and abis != {args.expected_abi}:
    raise SystemExit(f"Expected only {args.expected_abi}, got {sorted(abis)}")
print(f"{'Component':36} {'Packed':>14} {'Expanded':>14}")
for group, (packed, expanded) in sorted(groups.items(), key=lambda item: -item[1][0]):
    print(f"{group:36} {mb(packed):>14} {mb(expanded):>14}")
print("Largest native entries:")
for packed, expanded, path in sorted(native, reverse=True)[:12]:
    print(f"{mb(packed):>14} {mb(expanded):>14} {path}")
print("Expanded ZIP entry sizes are not the Android Settings installed-storage measurement.")
