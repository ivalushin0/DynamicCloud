#!/system/bin/sh
# Leave the phone as it was: system heads-up back on, our services out of the secure lists.
PKG=app.dynamiccloud
settings put global heads_up_notifications_enabled 1
# Status bar battery back (only the "battery" entry the capsule adds while charging).
bl=$(settings get secure icon_blacklist)
if [ -n "$bl" ] && [ "$bl" != "null" ]; then
    settings put secure icon_blacklist "$(echo "$bl" | tr ',' '\n' | grep -vx battery | paste -sd ',' -)"
fi

strip() {
    echo "$1" | tr ':' '\n' | grep -v "^$PKG/" | paste -sd ':' -
}
a=$(settings get secure enabled_accessibility_services)
[ -n "$a" ] && [ "$a" != "null" ] && settings put secure enabled_accessibility_services "$(strip "$a")"
n=$(settings get secure enabled_notification_listeners)
[ -n "$n" ] && [ "$n" != "null" ] && settings put secure enabled_notification_listeners "$(strip "$n")"
