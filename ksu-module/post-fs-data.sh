#!/system/bin/sh
# KernelSU unmounts modules for ordinary apps. Dynamic Cloud lives in this module, so its own
# process, SystemUI (quick-settings tile) and Settings (the Dynamic Cloud entry) must keep seeing
# the module files.
MODDIR=${0%/*}
. "$MODDIR/profiles.sh"
keep_all_mounted
