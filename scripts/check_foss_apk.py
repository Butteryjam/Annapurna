#!/usr/bin/env python3
"""Fail if a FOSS APK is too large or contains ML Kit or native libraries."""
import argparse, glob, os, re, shutil, subprocess, sys, zipfile
from pathlib import Path
MAX_BYTES = 25 * 1024 * 1024
FORBIDDEN = [b"com/google/mlkit", b"com.google.mlkit", b"com/google/android/gms/vision", b"com/google/android/gms/internal/mlkit", b"libmlkit", b"libtranslate_jni", b"libocr"]
def find_tool(name):
    found = shutil.which(name)
    if found:
        return found
    for root in [os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT")]:
        if root:
            hits = sorted(glob.glob(str(Path(root) / "build-tools" / "*" / name)))
            if hits:
                return hits[-1]
    return None
def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("apk")
    ap.add_argument("--max-mib", type=float, default=25)
    ap.add_argument("--expected-package", default="io.github.shashanks1011.annapurna")
    ap.add_argument("--expected-fingerprint", default="")
    ap.add_argument("--require-signed", action="store_true")
    args = ap.parse_args()
    apk = Path(args.apk)
    if not apk.is_file():
        print(f"FOSS APK not found: {apk}"); return 1
    size = apk.stat().st_size
    print(f"FOSS APK size: {size} bytes ({size / 1024 / 1024:.2f} MiB)")
    errors = []
    if size > args.max_mib * 1024 * 1024:
        errors.append(f"size {size} bytes exceeds {args.max_mib} MiB ceiling")
    with zipfile.ZipFile(apk) as z:
        names = z.namelist()
        native = [n for n in names if n.startswith("lib/") and not n.endswith("/") and not n.endswith("/libandroidx.graphics.path.so")]
        if native:
            errors.append("native libraries present: " + ", ".join(sorted(native)[:20]))
        for name in names:
            if name.endswith(".dex"):
                data = z.read(name).lower()
                for needle in FORBIDDEN:
                    if needle in data:
                        errors.append(f"ML Kit marker {needle.decode()} found in {name}")
        manifest = z.read("AndroidManifest.xml") if "AndroidManifest.xml" in names else b""
    package_ok = args.expected_package.encode("utf-16-le") in manifest or args.expected_package.encode() in manifest
    aapt = find_tool("aapt2") or find_tool("aapt")
    if aapt:
        out = subprocess.run([aapt, "dump", "badging", str(apk)], capture_output=True, text=True)
        m = re.search(r"package: name='([^']+)'", out.stdout)
        if m:
            print(f"Package: {m.group(1)}")
            package_ok = m.group(1) == args.expected_package
    if not package_ok:
        errors.append(f"package is not {args.expected_package}")
    if args.require_signed or args.expected_fingerprint:
        signer = find_tool("apksigner")
        if not signer:
            errors.append("apksigner not found for signed FOSS APK verification")
        else:
            out = subprocess.run([signer, "verify", "--print-certs", str(apk)], capture_output=True, text=True)
            text = out.stdout + out.stderr
            if out.returncode != 0:
                errors.append("apksigner verification failed: " + text.strip()[:500])
            m = re.search(r"SHA-256 digest:\s*([0-9a-fA-F:]+)", text)
            if m:
                digest = m.group(1).replace(":", "").upper()
                print(f"Signing certificate SHA-256: {digest}")
                expected = args.expected_fingerprint.replace(":", "").upper()
                if expected and digest != expected:
                    errors.append("signing fingerprint does not match the existing release key")
            elif args.require_signed:
                errors.append("no signing certificate digest found")
    if errors:
        for e in errors:
            print("ERROR:", e)
        return 1
    print("FOSS APK check passed: size, package, no ML Kit native libraries or markers.")
    return 0
if __name__ == "__main__":
    sys.exit(main())
