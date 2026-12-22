#!/system/bin/sh
# KernelSU / Magisk installer hook.
ui_print "- Dynamic Cloud: системное приложение в /system/priv-app"
ui_print "- Если система не загрузится: зажмите громкость вниз при загрузке"
ui_print "  (безопасный режим KernelSU отключит модули)"
set_perm_recursive "$MODPATH/system/priv-app" 0 0 0755 0644
set_perm_recursive "$MODPATH/system/etc" 0 0 0755 0644
