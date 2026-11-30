#!/usr/bin/env python3
"""Verify the built APK's manifest against its dex (CI gate).

Reads the merged manifest from the built APK (aapt2 dump xmltree),
lists every android:name for the application, each activity, service,
receiver and provider, and checks each one resolves to a class in
the APK's dex files (dexdump). Also checks:
  - package is app.arcadia
  - MainActivity is landscape-locked
  - no INTERNET permission (v1 is offline-first)

Usage: python3 tools/verify_manifest.py <apk>
Exits non-zero on any failure. This is the Rosie S4 lesson: a
manifest naming a class that does not exist kills the app at launch
while unit tests stay green.
"""
import glob
import os
import re
import subprocess
import sys
import zipfile


def run(cmd):
    out = subprocess.run(cmd, capture_output=True, text=True, errors="replace")
    if out.returncode != 0:
        print("command failed:", " ".join(cmd))
        print(out.stdout)
        print(out.stderr)
        sys.exit(1)
    return out.stdout


def main():
    apk = sys.argv[1]
    android_home = os.environ["ANDROID_HOME"]
    tools = sorted(glob.glob(os.path.join(android_home, "build-tools", "*")))
    bt = tools[-1]
    aapt2 = os.path.join(bt, "aapt2")
    dexdump = os.path.join(bt, "dexdump")

    # aapt2 37+ requires --file for xmltree.
    xml = run([aapt2, "dump", "xmltree", "--file", "AndroidManifest.xml", apk])
    # Parse element-by-element: only android:name attributes on
    # component elements (application / activity / service / receiver /
    # provider) are class names. A flat regex would also catch
    # uses-feature names, intent actions and permission names, which
    # are not classes. aapt2 prints enum attributes as raw numbers:
    # screenOrientation landscape = 0, portrait = 1.
    component_tags = {
        "application", "activity", "activity-alias",
        "service", "receiver", "provider",
    }
    names = []
    orientations = {}
    current_tag = None
    current_name = None
    for ln in xml.splitlines():
        m = re.match(r"\s*E: (\S+)", ln)
        if m:
            current_tag = m.group(1)
            current_name = None
            continue
        m = re.search(r'android:name\(0x[0-9a-f]+\)\s*=\s*"([^"]+)"', ln)
        if m and current_tag in component_tags:
            current_name = m.group(1)
            names.append(current_name)
            continue
        m = re.search(r"screenOrientation\(0x[0-9a-f]+\)\s*=\s*(\S+)", ln)
        if m and current_tag in component_tags and current_name:
            orientations[current_name] = m.group(1).strip('"')
    names = sorted(set(names))
    print("manifest component names:", names)
    print("screenOrientation values:", orientations)

    badging = run([aapt2, "dump", "badging", apk])
    package = re.search(r"package: name='([^']+)'", badging)
    pkg = package.group(1) if package else "?"
    print("package:", pkg)
    if pkg != "app.arcadia":
        print("FAIL: package is not app.arcadia")
        sys.exit(1)

    if "android.permission.INTERNET" in run([aapt2, "dump", "permissions", apk]):
        print("FAIL: INTERNET permission declared — v1 is offline-first")
        sys.exit(1)
    print("no INTERNET permission: OK")

    # MainActivity must be landscape-locked (enum 0, or the string).
    main_orient = None
    for name, value in orientations.items():
        if name.endswith("MainActivity"):
            main_orient = value
    print("MainActivity screenOrientation:", main_orient)
    if main_orient not in ("0", "landscape"):
        print("FAIL: MainActivity is not landscape-locked")
        sys.exit(1)

    # Resolve every manifest name in the dex.
    tmp = "/tmp/arcadia-dexcheck"
    subprocess.run(["rm", "-rf", tmp], check=False)
    os.makedirs(tmp, exist_ok=True)
    with zipfile.ZipFile(apk) as z:
        for name in z.namelist():
            if re.match(r"classes\d*\.dex$", name):
                z.extract(name, tmp)
    dex_classes = set()
    for dex in sorted(glob.glob(os.path.join(tmp, "classes*.dex"))):
        out = run([dexdump, dex])
        for cls in re.findall(r"Class descriptor\s*: 'L([^;]+);'", out):
            dex_classes.add(cls.replace("/", "."))

    failures = []
    for name in names:
        fq = name if "." in name else "app.arcadia." + name
        if fq.startswith("."):
            fq = "app.arcadia" + fq
        if fq not in dex_classes:
            failures.append((name, fq))
    for name, fq in failures:
        print(f"FAIL: manifest name {name} ({fq}) has no dex class")
    if failures:
        sys.exit(1)
    print(f"manifest verification OK: {len(names)} names resolve in dex")
    print("dex classes present:", len(dex_classes))


if __name__ == "__main__":
    main()
