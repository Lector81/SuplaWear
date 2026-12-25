#!/bin/sh
# Prawdziwa aktualizacja w emulatorze zegarka: stara wersja (0.0.1) znajduje na GitHubie najnowsze wydanie, pobiera je i instaluje
P=pl.lector.suplawear
LOG=ekrany/aktualizacja.txt; : > $LOG
okno() { adb shell uiautomator dump /sdcard/o.xml >/dev/null 2>&1; adb exec-out cat /sdcard/o.xml; }
zdjecie() { adb exec-out screencap -p > "ekrany/$1.png"; }
wersja() { adb shell dumpsys package $P | grep -m 1 versionName | tr -d ' \r'; }
koniec() { echo "BLAD: $1" | tee -a $LOG; okno | grep -o 'text="[^"]*"' | sort -u >> $LOG; adb logcat -d | grep -E "suplawear|FATAL|PackageInstaller" | tail -30 >> $LOG; zdjecie 49_blad; cat $LOG; exit 1; }
# $1 = wyrazenie na tekst; opcjonalnie $2 = co ma sie potem pojawic
dotknij() {
  k=0; while [ $k -lt 25 ]; do
    xy=$(okno | tr '>' '\n' | grep -E "text=\"($1)\"" | head -1 | sed 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}')
    if [ -n "$xy" ]; then adb shell input tap $xy; echo "OK dotkniete: $1" >> $LOG; sleep 3; [ -z "$2" ] && return 0; okno | grep -qE "text=\"($2)\"" && return 0; fi
    k=$((k+1)); sleep 1
  done
  koniec "nie ma: $1 -> $2"
}
adb uninstall $P; adb install stara.apk
adb logcat -c
echo "przed: $(wersja)" >> $LOG
adb shell am start -W -n $P/.MainActivity
k=0; until okno | grep -q 'text="Nowa wersja'; do k=$((k+1)); [ $k -gt 20 ] && koniec "brak informacji o nowej wersji"; sleep 1; done
zdjecie 40_nowa_wersja_na_liscie
dotknij "Nowa wersja [0-9.]*" "Aktualizuj"
zdjecie 41_aktualizacje
dotknij "Aktualizuj" "Otwórz ustawienie"
zdjecie 42_prosba_o_zgode
adb shell cmd package resolve-activity --brief -a android.settings.MANAGE_UNKNOWN_APP_SOURCES -d package:$P | tail -1 >> $LOG
dotknij "Otwórz ustawienie"
sleep 2; zdjecie 43_ustawienie_systemu; okno | grep -o 'text="[^"]*"' | sort -u >> $LOG
adb shell appops set $P REQUEST_INSTALL_PACKAGES allow          # to samo robi przelacznik na ekranie systemu
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell am start -W -n $P/.MainActivity
sleep 2; zdjecie 44_pobieranie
k=0; until okno | grep -qiE 'text="(update|install|aktualizuj aplikacj.*|zainstaluj)"'; do k=$((k+1)); [ $k -gt 40 ] && koniec "system nie zapytal o instalacje"; sleep 1; done
zdjecie 45_pytanie_systemu; okno | grep -o 'text="[^"]*"' | sort -u >> $LOG
dotknij "[Uu]pdate|UPDATE|[Ii]nstall|INSTALL"
k=0; while [ "$(wersja)" = "versionName=0.0.1" ]; do k=$((k+1)); [ $k -gt 30 ] && koniec "wersja sie nie zmienila"; sleep 1; done
echo "po: $(wersja)" >> $LOG
echo "Aktualizacja dziala" >> $LOG; cat $LOG
