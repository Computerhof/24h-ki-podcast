#!/usr/bin/env bash
# Lässt den laufenden Emulator als Samsung-Gerät gelten (Build.MANUFACTURER = samsung), damit die App ihre
# Samsung-Zweige zeigt. One UI und den Auto Blocker selbst gibt es dadurch nicht.
# Braucht ein Abbild mit Root-Zugang und einen mit -writable-system gestarteten Emulator.
set -euo pipefail

wait_boot() {
  adb wait-for-device
  for _ in $(seq 1 90); do
    if [ "$(timeout 10 adb shell getprop sys.boot_completed 2> /dev/null | tr -d '\r')" = "1" ]; then sleep 10; return 0; fi
    sleep 2
  done
  echo "::error::Der Emulator ist nach dem Neustart nicht hochgefahren"; exit 1
}
restart() { adb reboot; sleep 5; wait_boot; adb root > /dev/null; sleep 3; adb wait-for-device; }

adb root > /dev/null; sleep 3; adb wait-for-device
# Der erste Aufruf schaltet die Prüfung der Systempartitionen ab, der zweite macht sie nach dem Neustart beschreibbar.
adb remount || true
restart
adb remount
adb shell 'for f in /system/build.prop /system/product/etc/build.prop /product/etc/build.prop /system_ext/etc/build.prop \
    /vendor/build.prop /vendor/odm/etc/build.prop /odm/etc/build.prop; do
  [ -f "$f" ] && sed -i "s/^\(ro\.product\.\([a-z_]*\.\)\{0,1\}manufacturer\)=.*/\1=samsung/" "$f"
done; sync'
restart
manufacturer="$(adb shell getprop ro.product.manufacturer | tr -d '\r')"
echo "Hersteller laut System: $manufacturer"
[ "$manufacturer" = samsung ] || { echo "::error::Der Hersteller lässt sich nicht nachstellen"; exit 1; }
