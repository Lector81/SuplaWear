#!/bin/bash
# Instalator dla Windows sprawdzany z pozornym adb: rozne sytuacje, bez zegarka. Wymaga pwsh.
cd "$(dirname "$0")/.." || exit 1
baza=$(mktemp -d); echo x > "$baza/a.apk"; bledy=0; nr=0
cat > "$baza/adb" <<'A'
#!/bin/bash
# Stan pozornego zegarka to puste pliki w folderze $STAN
echo "$*" >> "$STAN/log"
has() { [ -e "$STAN/$1" ]; }
case "$*" in
  "mdns services") echo "List of discovered mdns services"
    has mdns_pair && printf 'adb-X\t_adb-tls-pairing._tcp\t192.168.1.20:37123\n'
    has mdns_conn && has paired && printf 'adb-X\t_adb-tls-connect._tcp.\t192.168.1.20:40001\n' ;;
  devices) echo "List of devices attached"
    has telefon && printf 'TEL1\tdevice\n'
    has conn && printf '192.168.1.20:40001\tdevice\nadb-X._adb-tls-connect._tcp\tdevice\n'
    has drugi && printf 'ZEG2\tdevice\n' ;;
  "connect 192.168.1.20:40001") if has paired; then touch "$STAN/conn"; echo "connected to 192.168.1.20:40001"; else echo "failed to connect"; fi ;;
  connect*) echo "failed to connect to $2" ;;
  "pair 192.168.1.20:37123 123456") touch "$STAN/paired"; echo "Enter pairing code: Successfully paired to 192.168.1.20:37123 [guid=adb-X]" ;;
  pair*) echo "error: protocol fault" >&2; exit 1 ;;
  "-s TEL1 shell getprop ro.build.characteristics") echo nosdcard ;;
  *characteristics) echo nosdcard,watch ;;
  "-s ZEG2 shell getprop ro.serialno") echo S2 ;;
  *ro.serialno) echo S1 ;;
  "-s ZEG2 shell getprop ro.product.model") echo "Pixel Watch" ;;
  *ro.product.model) echo SM-R870 ;;
  *uninstall*) touch "$STAN/odinstalowana"; echo Success ;;
  *install*)
    has konflikt && ! has odinstalowana && { echo "adb: failed to install: Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: x]" >&2; exit 1; }
    has stary && { echo "Failure [INSTALL_FAILED_OLDER_SDK]" >&2; exit 1; }
    echo "Performing Streamed Install"; echo Success ;;
esac
A
chmod +x "$baza/adb"
proba() { # nazwa | stan | odpowiedzi | kod wyjscia | tekst na ekranie | polecenie w dzienniku (! = nie moze byc)
  nr=$((nr+1)); export STAN="$baza/$nr"; mkdir "$STAN"; for s in $2; do touch "$STAN/$s"; done
  printf "$3" | timeout 90 pwsh -NoProfile -File instalator/instaluj.ps1 -Adb "$baza/adb" -Apk "$baza/a.apk" -Czekaj 1 > "$STAN/ekran" 2>&1; k=$?
  ok=1; [ $k = "$4" ] || ok=0; grep -qF -- "$5" "$STAN/ekran" || ok=0
  case "$6" in "!"*) grep -qF -- "${6#!}" "$STAN/log" && ok=0 ;; *) grep -qF -- "$6" "$STAN/log" || ok=0 ;; esac
  if [ $ok = 1 ]; then echo "ok  : $1"; else echo "BLAD: $1 (kod $k)"; cat "$STAN/ekran" "$STAN/log"; bledy=$((bledy+1)); fi
}
I="install -r"
proba "sparowany wczesniej: bez pytan"            "paired mdns_conn"            '\n' 0 "Gotowe!" "-s 192.168.1.20:40001 $I"
proba "znaleziony w sieci: wystarczy kod"         "mdns_pair mdns_conn"         '\n123 456\n' 0 "Gotowe!" "$I"
proba "wpisany adres i osobny port"               ""                            '\n192.168.1.20:37123\n123456\n40001\n' 0 "Gotowe!" "$I"
proba "zly adres, potem dobry"                    "mdns_conn"                   '\n192.168.1.20\n192.168.1.20:37123\n123456\n' 0 "razem z portem" "$I"
proba "zly port, potem dobry"                     ""                            '\n192.168.1.20:37123\n123456\n5\n37123\n40001\n' 0 "inny niż przy parowaniu" "$I"
proba "zly kod, druga proba dobra"                "mdns_pair mdns_conn"         '\n000000\nT\n123456\n' 0 "Parowanie się nie udało" "$I"
proba "rezygnacja po zlym kodzie"                 "mdns_pair"                   '\n000000\nN\n' 1 "nic nie zainstalowano" "!install"
proba "sam telefon: niczego na nim nie instaluje" "telefon"                     '\n1\n2\n3\n' 1 "Uruchom instalator jeszcze raz" "!install"
proba "telefon i zegarek: tylko zegarek"          "telefon conn"                '\n' 0 "SM-R870" "!-s TEL1 install"
proba "dwa zegarki: wybor"                        "conn drugi"                  '\n2\n' 0 "Pixel Watch" "-s ZEG2 $I"
proba "inny podpis, zgoda na usuniecie"           "conn konflikt"               '\nT\n' 0 "Gotowe!" "uninstall pl.lector.suplawear"
proba "inny podpis, bez zgody"                    "conn konflikt"               '\nN\n' 1 "nic się nie zmieniło" "!uninstall"
proba "za stary system"                           "conn stary"                  '\n' 1 "Wear OS 3" "$I"
[ $bledy = 0 ] && echo "wszystko dobrze" || { echo "BLEDOW: $bledy"; exit 1; }
