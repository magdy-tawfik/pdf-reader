#!/usr/bin/env bash
# Runs inside the GitHub Actions emulator. Takes real screenshots of the app.
set -x
mkdir -p shots

PKG=com.tawfik.pdfreader
BOOKS=("ألف_ليلة_وليلة" "ديوان_المتنبي" "رحلة_ابن_بطوطة")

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
for i in 1 2 3; do adb push "samples/$i.pdf" "/data/local/tmp/${BOOKS[$((i-1))]}.pdf"; done
adb shell "chmod 644 /data/local/tmp/*.pdf; ls -l /data/local/tmp"
adb shell "mkdir -p /sdcard/Android/data/$PKG/files"
for i in 1 2 3; do adb push "samples/$i.pdf" "/sdcard/Android/data/$PKG/files/${BOOKS[$((i-1))]}.pdf"; done

# 1. first launch: empty library
adb shell am start -n $PKG/.MainActivity
sleep 6
shot 01_library_empty
resumed

start_view() {
  adb shell am start -a android.intent.action.VIEW -n $PKG/.MainActivity \
    -d "file:///data/local/tmp/$1" -t application/pdf
  sleep 6
}

open_pdf() { # $1 = arabic file name, $2 = ascii fallback
  start_view "$1.pdf"
  if resumed | grep -q ReaderActivity; then return 0; fi
  adb shell am start -a android.intent.action.VIEW -n $PKG/.MainActivity \
    -d "file:///sdcard/Android/data/$PKG/files/$1.pdf" -t application/pdf
  sleep 6
  if resumed | grep -q ReaderActivity; then return 0; fi
  adb push "samples/$2.pdf" "/data/local/tmp/$2.pdf"
  adb shell "chmod 644 /data/local/tmp/$2.pdf"
  start_view "$2.pdf"
  resumed | grep -q ReaderActivity
}

# 2. first book -> reading screen (cover page)
open_pdf "${BOOKS[0]}" 1 && shot 02_reader_cover || echo "OPEN 1 FAILED"
resumed

# 3. scroll to the next page -> text page
adb shell input swipe 540 1700 540 600 400
sleep 3
adb shell input swipe 540 1700 540 600 400
sleep 3
shot 03_reader_text
adb shell input keyevent KEYCODE_BACK
sleep 3

# 4. second book, then back
open_pdf "${BOOKS[1]}" 2 || echo "OPEN 2 FAILED"
resumed
adb shell input keyevent KEYCODE_BACK
sleep 3

# 5. third book, then back to the library
open_pdf "${BOOKS[2]}" 3 || echo "OPEN 3 FAILED"
resumed
adb shell input keyevent KEYCODE_BACK
sleep 3

# 6. library with three books on the shelves
adb shell am start -n $PKG/.MainActivity
sleep 10
shot 04_library
resumed

# 7. shelf scrolled a little
adb shell input swipe 540 1700 540 1100 300
sleep 3
shot 05_library_scrolled

adb shell input keyevent KEYCODE_HOME
adb logcat -d -v brief | tail -300 > shots/logcat.txt
adb shell dumpsys package $PKG | head -40 > shots/package.txt
ls -l shots
// rerun 1796569698
