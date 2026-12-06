#!/usr/bin/env bash
# Runs inside the GitHub Actions emulator. Takes real screenshots of the app.
set -x
mkdir -p shots

PKG=com.tawfik.pdfreader

shot() { adb exec-out screencap -p > "shots/$1.png"; }

resumed() { adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity' ; }

adb shell settings put system screen_off_timeout 1800000
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell getprop ro.build.version.sdk > shots/android-version.txt

adb install -r app.apk
adb shell pm list packages | grep -i tawfik

adb root
adb wait-for-device
adb shell "chmod 755 /data/local/tmp"
for i in 1 2 3; do adb push "samples/$i.pdf" "/data/local/tmp/$i.pdf"; done
adb shell "chmod 644 /data/local/tmp/*.pdf; ls -l /data/local/tmp"
adb shell "mkdir -p /sdcard/Android/data/$PKG/files"
for i in 1 2 3; do adb push "samples/$i.pdf" "/sdcard/Android/data/$PKG/files/$i.pdf"; done

# 1. first launch: empty library
adb shell am start -n $PKG/.MainActivity
sleep 6
shot 01_library_empty
resumed

open_pdf() {
  adb shell am start -a android.intent.action.VIEW -n $PKG/.MainActivity \
    -d "file:///data/local/tmp/$1.pdf" -t application/pdf
  sleep 6
  if resumed | grep -q ReaderActivity; then return 0; fi
  adb shell am start -a android.intent.action.VIEW -n $PKG/.MainActivity \
    -d "file:///sdcard/Android/data/$PKG/files/$1.pdf" -t application/pdf
  sleep 6
  resumed | grep -q ReaderActivity
}

# 2. open the first book -> reading screen
open_pdf 1 && shot 02_reader || echo "OPEN 1 FAILED"
resumed
adb shell input keyevent KEYCODE_BACK
sleep 3

# 3. open the second book -> reading screen (different title)
open_pdf 2 && shot 03_reader_b || echo "OPEN 2 FAILED"
resumed
adb shell input keyevent KEYCODE_BACK
sleep 3

# 4. third book, then back to the library
open_pdf 3 || echo "OPEN 3 FAILED"
resumed
adb shell input keyevent KEYCODE_BACK
sleep 3

# 5. library with three books on the shelves
adb shell am start -n $PKG/.MainActivity
sleep 10
shot 04_library
resumed

# 6. a second look after scrolling the shelf a little
adb shell input swipe 540 1600 540 1200 300
sleep 3
shot 05_library_scrolled

adb shell input keyevent KEYCODE_HOME
adb logcat -d -v brief | tail -300 > shots/logcat.txt
adb shell dumpsys package $PKG | head -40 > shots/package.txt
ls -l shots
