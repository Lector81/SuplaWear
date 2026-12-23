#!/bin/sh
# Zdjecia ekranow z przykladowymi danymi (emulator Wear OS)
mkdir -p ekrany
adb install -r SuplaWear.apk
adb logcat -c
shot() { # plik, ekran
  adb shell am force-stop pl.lector.suplawear
  if [ -n "$2" ]; then adb shell am start -W -n pl.lector.suplawear/.MainActivity --es demo "$2"; else adb shell am start -W -n pl.lector.suplawear/.MainActivity; fi
  sleep 4
  [ -n "$3" ] && adb shell $3 && sleep 2
  adb exec-out screencap -p > "ekrany/$1.png"
}
shot 01_start ""
shot 02_lista list
shot 03_lista_nizej list "input swipe 190 300 190 80 400"
shot 04_brama channel/1
shot 05_brama_przytrzymana channel/1 "input swipe 190 270 190 270 1300"
shot 06_swiatlo channel/4
shot 07_roleta channel/6
shot 08_termostat channel/7
shot 09_termometr channel/9
shot 10_ustawienia settings
shot 11_polaczenie connection
shot 12_kolejnosc order
shot 13_kolejnosc_lokalizacji order/locations
shot 14_kolejnosc_kanalow order/channels/2
adb logcat -d | grep -E "AndroidRuntime|suplawear|FATAL" | tail -100 > ekrany/dziennik.txt
! grep -q "FATAL EXCEPTION" ekrany/dziennik.txt
