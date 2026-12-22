#!/system/bin/sh
# Shared by post-fs-data.sh and service.sh: KernelSU app profiles with umount_modules=false.
# The uid comes from packages.list, which (unlike /data/data) is readable before the first unlock.
KSUD=/data/adb/ksud
MODDIR=${MODDIR:-${0%/*}}

keep_mounted() {
    pkg=$1
    [ -x "$KSUD" ] || return
    uid=$(grep "^$pkg " /data/system/packages.list 2>/dev/null | cut -d' ' -f2)
    [ -n "$uid" ] || return
    f="$MODDIR/profile-$pkg.json"
    echo "{\"key\":\"$pkg\",\"uid\":$uid,\"allow_su\":false,\"non_root\":{\"use_default\":false,\"umount_modules\":false}}" > "$f"
    "$KSUD" profile set "$f" >/dev/null 2>&1
}

keep_all_mounted() {
    keep_mounted app.dynamiccloud
    keep_mounted com.android.systemui
    keep_mounted com.android.settings
}
