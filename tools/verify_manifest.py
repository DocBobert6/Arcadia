#!/usr/bin/env python3
"""Verify the built APK's manifest against its dex (CI gate).

Reads the merged manifest from the built APK (aapt2 dump xmltree),
lists every android:name for the application, each activity, service,
receiver and provider, and checks each one resolves to a class in
the APK's dex files (dexdump). Also checks:
  - package is app.arcadia
  - MainActivity is landscape-locked
  - INTERNET and VIBRATE are declared (v0.2.2: box-art fetch
    only; v0.3.2: per-control haptics — the VIBRATE declaration
    is what makes Vibrator.vibrate() legal at all) and NO other
    declared permission appears — the only other entry is the
    build-added DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION

Usage: python3 tools/verify_manifest.py <apk>
Exits non-zero on any failure. This is the Rosie S4 lesson: a
manifest naming a class that does not exist kills the app at launch
while unit tests stay green.
Plus the Arcadia v0.1.1 lesson: the core .so can be present in the
APK with every static check green and still fail to load on device
— v0.1.0-phase1 shipped extractNativeLibs=false (the AGP default
for minSdk 24) and a bare-name dlopen, so the launch died with
"library not found". This gate therefore also requires
extractNativeLibs=true on the application element AND the core .so
present under lib/arm64-v8a in the APK. The bridge binary's
absolute-path dlopen is checked separately in android.yml
(strings on the built bridge .so), and the instrumented
CoreLoadTest proves the real load on an arm64 device.
"""


def parse_extract_native_libs(xml: str):
    """extractNativeLibs from aapt2 xmltree text -> True/False/None.

    aapt2 prints booleans either as the string ("true"/"false") or
    as a typed hex value, e.g.
    `android:extractNativeLibs(0x0101046d)=(type 0x12)0xffffffff`
    for true and `...0x00000000` for false. None means the
    attribute is absent entirely (not set anywhere in source).
    """
    for ln in xml.splitlines():
        m = re.search(r"extractNativeLibs\(0x[0-9a-f]+\)\s*=\s*(.+)", ln)
        if not m:
            continue
        v = m.group(1).strip().strip('"').lower()
        if "true" in v or "0xffffffff" in v:
            return True
        if "false" in v or v.endswith("0x00000000") or v.endswith("0x0"):
            return False
        return None
    return None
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

    # v0.1.1 load gate (static half): the installer must extract
    # native libs, or the core can never be dlopened on device.
    # The attribute must be explicitly true — absent means the AGP
    # default, which was false for minSdk 24 in v0.1.0-phase1.
    enl = parse_extract_native_libs(xml)
    print("extractNativeLibs:", enl)
    if enl is not True:
        print(
            "FAIL: android:extractNativeLibs is not true "
            f"(parsed: {enl}) — the core .so would never be extracted "
            "and dlopen would fail on device (v0.1.0-phase1 failure)"
        )
        sys.exit(1)
    print("extractNativeLibs=true: OK")

    # The core .so must be present under lib/arm64-v8a in the APK,
    # AND every .so under lib/ must carry a "lib" filename prefix.
    # v0.1.2 lesson (confirmed twice): AOSP's NativeLibrariesIterator
    # only extracts an APK entry if it ends .so AND its filename
    # starts with "lib". The v0.1.1 core was
    # genesis_plus_gx_libretro_android.so — no "lib" prefix — so the
    # installer skipped it on clean install AND update alike, and
    # dlopen failed even with extractNativeLibs=true and an
    # absolute-path dlopen. Any unprefixed .so under lib/ fails
    # the build here, so this can never ship again.
    with zipfile.ZipFile(apk) as z:
        names_in_apk = z.namelist()
        unprefixed = [
            n for n in names_in_apk
            if n.startswith("lib/") and n.endswith(".so")
            and not n.rsplit("/", 1)[-1].startswith("lib")
        ]
        if unprefixed:
            print(
                "FAIL: .so entries under lib/ without a 'lib' filename "
                f"prefix — the installer would skip them at install: {unprefixed}"
            )
            sys.exit(1)
        print("all .so entries under lib/ carry a 'lib' prefix: OK")
        core_entry = "lib/arm64-v8a/libgenesis_plus_gx_libretro_android.so"
        if core_entry not in names_in_apk:
            print(f"FAIL: core .so missing from APK: {core_entry}")
            sys.exit(1)
        core_size = z.getinfo(core_entry).file_size
        # Phase 3: the BlastEm core must be present too — same
        # lib-prefixed rule (checked above for every .so).
        blastem_entry = "lib/arm64-v8a/libblastem_libretro_android.so"
        if blastem_entry not in names_in_apk:
            print(f"FAIL: BlastEm core .so missing from APK: {blastem_entry}")
            sys.exit(1)
        blastem_size = z.getinfo(blastem_entry).file_size
    print(f"core .so present in APK: {core_entry} ({core_size} bytes)")
    print(f"BlastEm .so present in APK: {blastem_entry} ({blastem_size} bytes)")
    if core_size < 1_000_000:
        print(f"FAIL: core .so implausibly small: {core_size} bytes")
        sys.exit(1)
    if blastem_size < 1_000_000:
        print(f"FAIL: BlastEm .so implausibly small: {blastem_size} bytes")
        sys.exit(1)

    # v0.2.2: INTERNET is declared for one thing only — box-art
    # fetch from libretro-thumbnails — and v0.3.2 adds VIBRATE,
    # for the per-control haptics (without it every
    # Vibrator.vibrate() throws SecurityException and the
    # haptics are silently dead — the v0.3.0/v0.3.1 fault). No
    # other permission may appear. The one exception is
    # app.arcadia.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION, which
    # the build itself adds to every merged manifest (dynamic
    # broadcast receivers); it is not a declared permission and
    # grants nothing to the app.
    perms_out = run([aapt2, "dump", "permissions", apk])
    declared = set(re.findall(r"uses-permission: name='([^']+)'", perms_out))
    print("declared permissions:", sorted(declared))
    allowed = {
        "android.permission.INTERNET",
        "android.permission.VIBRATE",
        "app.arcadia.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
    }
    if declared != allowed:
        print(
            "FAIL: expected exactly "
            f"{sorted(allowed)}, found {sorted(declared)}"
        )
        sys.exit(1)
    print("permissions OK: INTERNET + VIBRATE (plus the build-added dynamic-receiver permission)")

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
