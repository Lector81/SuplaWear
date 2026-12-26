#!/bin/sh
# Zdjecia ekranow z przykladowymi danymi (emulator Wear OS)
mkdir -p ekrany
adb install -r SuplaWear.apk
adb shell input keyevent KEYCODE_WAKEUP
adb shell settings put global stay_on_while_plugged_in 15
sleep 60          # emulator po starcie dlugo pokazuje wlasny ekran powitalny
adb shell am force-stop com.google.android.wearable.setupwizard
adb logcat -c
shot() { # plik, ekran
  adb shell am force-stop pl.lector.suplawear
  if [ -n "$2" ]; then adb shell am start -W -n pl.lector.suplawear/.MainActivity --es demo "$2"; else adb shell am start -W -n pl.lector.suplawear/.MainActivity; fi
  sleep 4
  [ -n "$3" ] && adb shell $3 && sleep 2
  adb exec-out screencap -p > "ekrany/$1.png"
}
shot 00_rozgrzewka list
shot 01_start ""
shot 02_lista list
shot 03_lista_nizej list "input swipe 190 300 190 80 400"
shot 04_brama channel/1
shot 05_brama_przytrzymana channel/1 "input swipe 190 270 190 270 1300"
shot 06_swiatlo channel/4
shot 07_roleta channel/6
shot 08_termostat channel/7
shot 09_termometr channel/9
shot 15_gniazdko_z_licznikiem channel/11
shot 16_termostat_nizej channel/7 "input swipe 190 300 190 150 400"
shot 40_grupy groups
shot 41_grupa_swiatel channel/-1
shot 42_grupa_rolet channel/-2
shot 43_grupa_bram channel/-3
shot 43b_grupa_bram_nizej channel/-3 "input swipe 190 300 190 80 400"
shot 44_grupa_bram_bez_czujnika channel/-4
shot 45_kafelek_wybor_grupy tile/0 "input swipe 190 340 190 20 100"
shot 10_ustawienia settings
shot 10b_ustawienia_nizej settings "input swipe 190 300 190 80 400"
shot 11_polaczenie connection
shot 19_kafelek_wybor tile
shot 19b_kafelek_miejsce tile/0
shot 17_aktualizacje update
shot 18_aktualizacje_nizej update "input swipe 190 300 190 80 400"
shot 12_kolejnosc order
shot 13_kolejnosc_lokalizacji order/locations
shot 14_kolejnosc_kanalow order/channels/2
# Prawdziwe polaczenie: aplikacja -> TLS z wlasnym certyfikatem -> serwer testowy
openssl req -x509 -newkey rsa:2048 -nodes -keyout /tmp/k.pem -out /tmp/c.pem -days 2 -subj /CN=test 2>/dev/null
tests/uruchom.sh /tmp/serwer >/dev/null
socat OPENSSL-LISTEN:2016,reuseaddr,fork,cert=/tmp/c.pem,key=/tmp/k.pem,verify=0 EXEC:"/tmp/serwer serwer" 2>ekrany/serwer.txt &
S=$!
# Emulator potrafi na chwile zgubic siec: poczekaj na nia i zapisz jej stan
siec() { adb shell 'ping -c 1 -W 1 10.0.2.2 >/dev/null 2>&1 && echo jest || echo brak' | tr -d '\r'; }
i=0; while [ "$(siec)" != jest ] && [ $i -lt 30 ]; do i=$((i+1)); sleep 2; done
{ echo "siec przed polaczeniem: $(siec), prob oczekiwania: $i"; adb shell ip route; } > ekrany/siec.txt
adb shell am force-stop pl.lector.suplawear
adb shell am start -W -n pl.lector.suplawear/.MainActivity --es email ja@example.com --es server 10.0.2.2
# Aplikacja sama ponawia polaczenie, wiec czekamy na nie najwyzej 45 s
i=0; while ! grep -q "^polaczenie" ekrany/serwer.txt && [ $i -lt 45 ]; do i=$((i+1)); sleep 1; done
{ echo "czekanie na polaczenie: $i s"; echo "siec po: $(siec)"; } >> ekrany/siec.txt; cat ekrany/siec.txt
sleep 6; adb exec-out screencap -p > ekrany/20_polaczony_lista.png
adb shell am force-stop pl.lector.suplawear
adb shell am start -W -n pl.lector.suplawear/.MainActivity --es email ja@example.com --es server 10.0.2.2 --es channel 111; sleep 10
adb exec-out screencap -p > ekrany/21_polaczony_kanal.png
adb shell input tap 100 232; sleep 3; adb exec-out screencap -p > ekrany/22_po_poleceniu.png
# Grupa z serwera testowego: lista grup, strona, polecenie dla wszystkich naraz
adb shell am force-stop pl.lector.suplawear
adb shell am start -W -n pl.lector.suplawear/.MainActivity --es email ja@example.com --es server 10.0.2.2 --es channel -1; sleep 10
adb exec-out screencap -p > ekrany/23_grupa_polaczona.png
adb shell input tap 100 232; sleep 3; adb exec-out screencap -p > ekrany/24_grupa_po_poleceniu.png
adb shell input keyevent KEYCODE_HOME; sleep 3
# Ikona na liscie aplikacji (tylko do obejrzenia)
adb shell input keyevent 264; sleep 3; adb exec-out screencap -p > ekrany/29_lista_aplikacji.png
adb shell input keyevent KEYCODE_HOME; sleep 2
# Kafelek z kanalami zapisanymi po polaczeniu; dotkniecie otwiera strone kanalu
adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile --ecn component pl.lector.suplawear/.ChannelsTile | tee ekrany/kafelek.txt; sleep 5
adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index 0 | tee -a ekrany/kafelek.txt; sleep 6
adb exec-out screencap -p > ekrany/30_kafelek.png
adb shell input tap 120 130; sleep 5; adb exec-out screencap -p > ekrany/31_kanal_z_kafelka.png
adb shell dumpsys activity activities | grep -m 3 -i "resumed" | tee -a ekrany/kafelek.txt
# Kafelek z odczytami (termometr, termostat, grupa, brama): po minucie spojrzenie na niego laczy sie z serwerem i rozlacza, bez otwierania aplikacji
adb shell am force-stop pl.lector.suplawear
adb shell am start -W -n pl.lector.suplawear/.MainActivity --es email ja@example.com --es server 10.0.2.2 --es tile 115,101,-1,100; sleep 10
adb shell input keyevent KEYCODE_HOME; sleep 63
ile() { grep -c "^$1" ekrany/serwer.txt; }
P=$(ile polaczenie)
adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index 0 >/dev/null; sleep 2
adb exec-out screencap -p > ekrany/32_kafelek_odczyty.png; date +%H:%M:%S
sleep 14; adb exec-out screencap -p > ekrany/33_kafelek_po_odswiezeniu.png
echo "polaczenia przed: $P, po: $(ile polaczenie), zakonczone: $(ile koniec), godzina na zegarku: $(adb shell date +%H:%M:%S)" | tee ekrany/odswiezanie.txt
[ "$(ile polaczenie)" = $((P+1)) ] && [ "$(ile koniec)" = "$(ile polaczenie)" ] && echo "odswiezanie dziala" | tee -a ekrany/odswiezanie.txt
adb shell input swipe 192 192 192 192 1500; sleep 2; adb exec-out screencap -p > ekrany/34_przytrzymany_kafelek.png
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell am start -W -a pl.lector.suplawear.KAFELEK -n pl.lector.suplawear/.TileConfigActivity; sleep 3; adb exec-out screencap -p > ekrany/35_edycja_kafelka.png
adb shell input keyevent KEYCODE_HOME; sleep 1
kill $S
cat ekrany/serwer.txt
adb logcat -d | grep -E "AndroidRuntime|suplawear|FATAL" | tail -100 > ekrany/dziennik.txt
# Instalator dla Windows na emulatorze zegarka: ma rozpoznac zegarek i wgrac aplikacje
echo | pwsh -NoProfile -File instalator/instaluj.ps1 -Adb "$(command -v adb)" -Apk SuplaWear.apk -Port 5037 | tee ekrany/instalator.txt
tests/aktualizacja.sh
grep -q "Aktualizacja dziala" ekrany/aktualizacja.txt && grep -q "Gotowe!" ekrany/instalator.txt && ! grep -q "FATAL EXCEPTION" ekrany/dziennik.txt && grep -q "odswiezanie dziala" ekrany/odswiezanie.txt && grep -q "^akcja 60 kanal" ekrany/serwer.txt && grep -q "^akcja 60 grupa 1$" ekrany/serwer.txt && grep -q "topResumedActivity=.*suplawear" ekrany/kafelek.txt
