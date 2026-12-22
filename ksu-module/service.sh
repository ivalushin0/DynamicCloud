#!/system/bin/sh
# Runs as root after boot: grants what a privileged app can't get from the manifest alone.
PKG=app.dynamiccloud

until [ "$(getprop sys.boot_completed)" = "1" ]; do sleep 2; done
sleep 5

# Profiles again (a package update or data wipe resets them). A process that already started
# without the module files is restarted so it gets a mount namespace that has them.
MODDIR=${0%/*}
. "$MODDIR/profiles.sh"
keep_all_mounted
pid=$(pidof $PKG)
if [ -n "$pid" ] && [ ! -f "/proc/$pid/root/system/priv-app/DynamicCloud/DynamicCloud.apk" ]; then
    kill "$pid"
fi

# Runtime permissions (visualizer, contact shortcuts, headphone names).
for p in RECORD_AUDIO CALL_PHONE READ_CONTACTS BLUETOOTH_CONNECT DUMP ACCESS_FINE_LOCATION; do
    pm grant $PKG android.permission.$p 2>/dev/null
done

# Brightness slider; one-time codes that Android 15+ hides from notification listeners.
appops set $PKG WRITE_SETTINGS allow
appops set $PKG RECEIVE_SENSITIVE_NOTIFICATIONS allow
# "Do not disturb" access, so the ringer toggle can reach silent mode.
cmd notification allow_dnd $PKG 2>/dev/null

# Accessibility service + notification listener stay on.
A11Y=$PKG/$PKG.service.IslandService
NLS=$PKG/$PKG.service.NotifService
cur=$(settings get secure enabled_accessibility_services)
case ":$cur:" in
    *":$A11Y:"*) ;;
    *) if [ -z "$cur" ] || [ "$cur" = "null" ]; then new=$A11Y; else new="$cur:$A11Y"; fi
       settings put secure enabled_accessibility_services "$new" ;;
esac
# The master switch can be reset by the system (e.g. when a package update is removed).
settings put secure accessibility_enabled 1
cur=$(settings get secure enabled_notification_listeners)
case ":$cur:" in
    *":$NLS:"*) ;;
    *) if [ -z "$cur" ] || [ "$cur" = "null" ]; then new=$NLS; else new="$cur:$NLS"; fi
       settings put secure enabled_notification_listeners "$new" ;;
esac
