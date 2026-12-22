"""Packs the KernelSU module: ksu-module/ + the built APK -> dist/DynamicCloud-<version>-ksu.zip.

Usage: python tools/build_module.py [debug|release]
"""
import re
import sys
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parent.parent
variant = sys.argv[1] if len(sys.argv) > 1 else "release"
apk = root / f"app/build/outputs/apk/{variant}/app-{variant}.apk"
if not apk.exists():
    sys.exit(f"APK not found: {apk} (build it first)")

gradle = (root / "app/build.gradle.kts").read_text(encoding="utf-8")
version = re.search(r'versionName = "([^"]+)"', gradle).group(1)
code = re.search(r"versionCode = (\d+)", gradle).group(1)

# Boot safety: every privileged permission the APK asks for must be in the privapp whitelist,
# otherwise system_server refuses to boot (ro.control_privapp_permissions=enforce).
import subprocess

PRIVILEGED = {
    "android.permission.WRITE_SECURE_SETTINGS", "android.permission.ACCESS_SMARTSPACE", "android.permission.BIND_APPWIDGET",
    "android.permission.STATUS_BAR", "android.permission.BLUETOOTH_PRIVILEGED", "android.permission.DUMP", "android.permission.MEDIA_CONTENT_CONTROL", "android.permission.MODIFY_PHONE_STATE",
    "android.permission.BROADCAST_CLOSE_SYSTEM_DIALOGS", "android.permission.INTERACT_ACROSS_USERS", "android.permission.ACCESS_NOTIFICATIONS",
    "android.permission.OBSERVE_GRANT_REVOKE_PERMISSIONS", "android.permission.CAPTURE_AUDIO_OUTPUT", "android.permission.READ_FRAME_BUFFER",
}
sdk = Path("D:/DevTools/android-sdk/build-tools")
aapt2 = sorted(sdk.glob("*/aapt2.exe"))[-1]
dump = subprocess.run([str(aapt2), "dump", "permissions", str(apk)], capture_output=True, text=True).stdout
requested = set(re.findall(r"name='([^']+)'", dump))
whitelist = set(re.findall(r'permission name="([^"]+)"', (root / "ksu-module/system/etc/permissions/privapp-permissions-app.dynamiccloud.xml").read_text(encoding="utf-8")))
missing = (requested & PRIVILEGED) - whitelist
if missing:
    sys.exit(f"STOP: privileged permissions not whitelisted (would bootloop): {sorted(missing)}")
print("privileged permissions whitelisted:", sorted(requested & PRIVILEGED))

out = root / "dist" / f"DynamicCloud-{version}-ksu.zip"
out.parent.mkdir(exist_ok=True)
src = root / "ksu-module"
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
    for f in sorted(src.rglob("*")):
        if f.is_dir():
            continue
        rel = f.relative_to(src).as_posix()
        data = f.read_bytes()
        if rel == "module.prop":
            data = data.decode("utf-8").replace("@VERSION@", "v" + version).replace("@VERSION_CODE@", code).encode("utf-8")
        if rel.endswith(".sh"):
            # Scripts must have Unix line endings to run on the phone.
            data = data.replace(b"\r\n", b"\n")
        z.writestr(rel, data)
    z.write(apk, "system/priv-app/DynamicCloud/DynamicCloud.apk")
print(out)

if variant == "release":
    import json
    update_json = root / "update.json"
    update_json.write_text(
        json.dumps(
            {
                "version": f"v{version}",
                "versionCode": int(code),
                "zipUrl": f"https://github.com/ivalushin0/DynamicCloud/releases/download/v{version}/DynamicCloud-{version}-ksu.zip",
                "changelog": "https://raw.githubusercontent.com/ivalushin0/DynamicCloud/main/CHANGELOG.md",
            },
            indent=2,
            ensure_ascii=False,
        ) + "\n",
        encoding="utf-8",
    )
    print("updated:", update_json)
