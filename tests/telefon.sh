#!/bin/sh
# Urzadzenie bez klawiatury Wear OS (telefon): wpisanie serwera i e-maila nie moze zamykac aplikacji
adb install -r SuplaWear.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
sleep 20
adb logcat -c
okno() { adb shell uiautomator dump /sdcard/o.xml >/dev/null 2>&1; adb exec-out cat /sdcard/o.xml; }
# Wolny emulator potrafi zaslonic aplikacje pytaniem o zawieszony ekran startowy
czekaj() {
  xy=$(okno | tr '>' '\n' | grep -F 'text="Wait"' | sed 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\].*/\1 \2/' | awk '{print $1+20, $2+20}')
  [ -z "$xy" ] || { echo "zamykam okno zawieszonego programu"; adb shell input tap $xy; }
}
jest() { i=0; while [ $i -lt 10 ]; do okno | grep -qF "text=\"$1\"" && { echo "OK widac: $1"; return 0; }; i=$((i+1)); czekaj; sleep 1; done; koniec "nie widac: $1"; }
dotknij() { # tekst na ekranie
  jest "$1"
  xy=$(okno | tr '>' '\n' | grep -F "text=\"$1\"" | head -1 | sed 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}')
  adb shell input tap $xy; sleep 2
}
zdjecie() { adb exec-out screencap -p > "telefon_$1.png"; }
koniec() { echo "BLAD: $1"; okno | grep -o 'text="[^"]*"'; adb logcat -d | grep -A 15 "FATAL EXCEPTION"; zdjecie blad; exit 1; }
adb shell am start -W -n pl.lector.suplawear/.MainActivity
dotknij "Połączenie"
zdjecie 1
dotknij "Serwer"
adb shell input text 10.0.2.2; sleep 1
dotknij "OK"
jest "10.0.2.2"
dotknij "E-mail konta"
adb shell input text ja@example.com; sleep 1
zdjecie 2
dotknij "OK"
jest "ja@example.com"
zdjecie 3
adb logcat -d | grep "FATAL EXCEPTION" && koniec "aplikacja sie zamknela"
echo "Wpisywanie dziala"
